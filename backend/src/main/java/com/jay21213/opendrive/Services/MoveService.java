package com.jay21213.opendrive.Services;

import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.jay21213.opendrive.Entity.*;

import java.util.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;
import static org.springframework.http.HttpStatus.CONFLICT;

@Service
@RequiredArgsConstructor
public class MoveService {
    private final MongoTemplate db;
    private final FolderService folders;
    @org.springframework.beans.factory.annotation.Value("${drive.move.transactions:true}")
    private boolean transactions;

    private List<String> replacePrefix(List<String> path,String id,List<String> target) {
        var result = new ArrayList<>(target);
        result.addAll(path.subList(path.indexOf(id),path.size()));
        return result;
    }

    public void move(String user,String id,boolean directory,String destination) {
        var target = folders.childPath(user,destination);
        if (!directory) {
            var file = folders.file(user,id);
            FolderService.available(file.isDeleting() || Boolean.TRUE.equals(file.getTrashed()));
            folders.parents(user,file.getAncestors());
            folders.unique(user,destination,file.getName(),id);
            file.setFolderId(destination);
            file.setAncestors(target);
            db.save(file);
            return;
        }
        if (target.contains(id)) throw new ResponseStatusException(CONFLICT,"Choose a folder outside this subtree.");
        var root = folders.folder(user,id);
        FolderService.mutable(root);
        FolderService.available(root.isDeleting() || Boolean.TRUE.equals(root.getTrashed()));
        folders.parents(user,root.getAncestors());
        folders.unique(user,destination,root.getName(),id);
        if (destination.equals(root.getParentFolderId())) return;
        var descendants = query(where("userId").is(user).and("ancestors").is(id));
        // Include trashed children so their restore path stays correct.
        var dirs = db.find(descendants,Folder.class);
        var files = db.find(descendants,FileItem.class);
        Runnable apply = () -> {
            for (var child : dirs) {
                child.setAncestors(replacePrefix(child.getAncestors(),id,target));
                db.save(child);
            }
            for (var file : files) {
                file.setAncestors(replacePrefix(file.getAncestors(),id,target));
                db.save(file);
            }
            root.setParentFolderId(destination);
            root.setAncestors(target);
            db.save(root);
        };
        if (transactions && (!dirs.isEmpty() || !files.isEmpty())) {
            var tx = new TransactionTemplate(new MongoTransactionManager(db.getMongoDatabaseFactory()));
            tx.executeWithoutResult(status -> apply.run());
        } else apply.run();
    }
}

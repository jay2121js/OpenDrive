package com.jay21213.opendrive.Services;

import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.jay21213.opendrive.Entity.*;

import static com.jay21213.opendrive.Services.FolderService.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;
import static org.springframework.http.HttpStatus.CONFLICT;

@Service
@RequiredArgsConstructor
public class DriveCleanupService {
    private final MongoTemplate db;
    private final FolderService folders;
    private final CloudinaryService cloud;

    private void purge(FileItem item) {
        cloud.deleteFile(item.getCloudinaryPublicId(),item.getCloudinaryType());
        db.remove(query(owned(item.getUserId(),item.getId())),FileItem.class);
    }

    private static void checkTrash(Boolean trashed) {
        if (!Boolean.TRUE.equals(trashed))
            throw new ResponseStatusException(CONFLICT, "Move this item to Trash first");
    }

    public boolean deleteFile(String user, String id) {
        var item = folders.file(user,id);
        checkTrash(item.getTrashed());
        item.setDeleting(true);
        db.save(item);
        purge(item);
        return true;
    }

    public boolean deleteFolder(String user, String id) {
        var folder = folders.folder(user,id);
        mutable(folder);
        checkTrash(folder.getTrashed());
        // Keep the parent as a retry handle until every child has been removed.
        folder.setDeleting(true);
        db.save(folder);
        var descendants = query(where("userId").is(user).and("ancestors").is(id));
        for (var item : db.find(descendants,FileItem.class)) purge(item);
        db.remove(descendants,Folder.class);
        db.remove(query(owned(user,id)),Folder.class);
        return true;
    }
}

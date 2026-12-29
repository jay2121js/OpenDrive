package com.jay21213.opendrive.Services;

import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.jay21213.opendrive.Entity.FileItem;
import com.jay21213.opendrive.Entity.Folder;

import java.util.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class FolderService {
    private final MongoTemplate db;

    static Criteria owned(String user, String id) {
        if (user == null || user.isBlank() || id == null || id.isBlank())
            throw new ResponseStatusException(BAD_REQUEST, "Missing identifier");
        return where("userId").is(user).and("_id").is(id);
    }

    static String clean(String name) {
        if (name == null || name.isBlank() || name.strip().length() > 255)
            throw new ResponseStatusException(BAD_REQUEST, "Name must contain 1 to 255 characters");
        String value = name.strip();
        if (value.equals(".") || value.equals("..") || value.contains("/") || value.contains("\\")
                || value.chars().anyMatch(Character::isISOControl))
            throw new ResponseStatusException(BAD_REQUEST,"Use a name without path separators or control characters");
        return value;
    }

    Folder folder(String user, String id) {
        return require(db.findOne(query(owned(user,id)), Folder.class));
    }

    FileItem file(String user, String id) {
        return require(db.findOne(query(owned(user,id)), FileItem.class));
    }

    static <T> T require(T value) {
        if (value == null) throw new ResponseStatusException(NOT_FOUND, "Item not found");
        return value;
    }

    static void mutable(Folder folder) {
        if (folder.getParentFolderId() == null || folder.getId().equals(folder.getUserId()))
            throw new ResponseStatusException(CONFLICT, "Root folder is protected");
    }

    static void available(boolean deleting) {
        if (deleting) throw new ResponseStatusException(CONFLICT, "Retry permanent deletion first");
    }

    List<Folder> parents(String user, List<String> ancestors) {
        if (ancestors.isEmpty()) return List.of();
        var matches = db.find(query(where("userId").is(user).and("_id").in(ancestors)), Folder.class);
        Map<String,Folder> index = new HashMap<>();
        matches.forEach(f -> index.put(f.getId(), f));
        return ancestors.stream().map(id -> {
            var parent = require(index.get(id));
            if (Boolean.TRUE.equals(parent.getTrashed()) || parent.isDeleting())
                throw new ResponseStatusException(CONFLICT, "Restore the parent folder first");
            return parent;
        }).toList();
    }

    List<String> childPath(String user, String parent) {
        var path = new ArrayList<>(folder(user,parent).getAncestors());
        path.add(parent);
        parents(user,path);
        return path;
    }

    // Names are unique per parent across visible files and folders, including restores.
    String unique(String user, String parent, String name, String exclude) {
        String value = clean(name);
        var match = java.util.regex.Pattern.compile("^"+java.util.regex.Pattern.quote(value)+"$",
                java.util.regex.Pattern.CASE_INSENSITIVE);
        for (boolean directory : List.of(true,false)) {
            var criteria = where("userId").is(user).and("trashed").is(false)
                    .and(directory?"parentFolderId":"folderId").is(parent).and("name").regex(match);
            if (exclude != null) criteria.and("_id").ne(exclude);
            if (db.exists(query(criteria),directory?Folder.class:FileItem.class))
                throw new ResponseStatusException(CONFLICT,"Name already in use. Rename the existing item or choose another name.");
        }
        return value;
    }

    public Folder createFolder(String name, String user, String parent, String rootId) {
        if (parent == null && !user.equals(rootId)) throw new ResponseStatusException(BAD_REQUEST);
        var path = parent == null ? List.<String>of() : childPath(user,parent);
        return db.insert(Folder.builder().name(parent==null?clean(name):unique(user,parent,name,null)).userId(user).id(rootId)
                .ancestors(path).parentFolderId(parent).build());
    }

    public void rename(String user, String id, String name) {
        var item = folder(user,id);
        mutable(item);
        available(item.isDeleting());
        if (Boolean.TRUE.equals(item.getTrashed()))
            throw new ResponseStatusException(CONFLICT, "Restore before renaming");
        parents(user,item.getAncestors());
        item.setName(unique(user,item.getParentFolderId(),name,id));
        db.save(item);
    }

    public void changeFolder(String user, String id, boolean trashAction, boolean value) {
        var f = folder(user,id);
        mutable(f);
        available(f.isDeleting());
        parents(user,f.getAncestors());
        if (trashAction) {
            if (Objects.equals(f.getTrashed(),value)) return;
            if (!value) unique(user,f.getParentFolderId(),f.getName(),id);
            f.setTrashedAt(value ? java.time.Instant.now() : null);
            f.setTrashed(value);
        } else {
            if (Boolean.TRUE.equals(f.getTrashed())) throw new ResponseStatusException(CONFLICT);
            f.setFavorite(value);
        }
        db.save(f);
    }
}

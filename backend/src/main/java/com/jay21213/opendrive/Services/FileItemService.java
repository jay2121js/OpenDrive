package com.jay21213.opendrive.Services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.jay21213.opendrive.Entity.FileItem;

import java.time.Instant;
import java.util.Objects;

import static com.jay21213.opendrive.Services.FolderService.*;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class FileItemService {
    private final MongoTemplate db;
    private final FolderService folders;
    private final CloudinaryService cloud;
    private final DriveQueryService reads;

    private static void checkSpace(long remaining, long bytes) {
        if (bytes < 0 || bytes > remaining)
            throw new ResponseStatusException(CONFLICT,
                    "Not enough storage. Permanently delete items from Trash to free space.");
    }

    public FileItem upload(String user, String parent, String name, MultipartFile file) {
        if (file == null || file.isEmpty()) throw new ResponseStatusException(BAD_REQUEST, "Empty upload");
        var path = folders.childPath(user,parent);
        var item = FileItem.builder().id(new ObjectId().toHexString()).name(folders.unique(user,parent,name,null))
                .userId(user).folderId(parent).ancestors(path).mimeType(file.getContentType()).build();
        // The controller serializes writes for this owner through the complete upload.
        var usage = reads.usage(user);
        long remaining = usage.totalStorageLimit() - usage.usedStorage();
        checkSpace(remaining,file.getSize());
        var asset = cloud.uploadFile(file);
        item.setCloudinaryPublicId(asset.get("public_id"));
        item.setCloudinaryType(asset.get("resource_type"));
        item.setCloudinaryUrl(asset.get("secure_url"));
        try {
            item.setSize(Long.parseLong(asset.get("size")));
            checkSpace(remaining,item.getSize());
            return db.insert(item);
        } catch (RuntimeException failure) {
            // A lost acknowledgement may mean the insert succeeded. Never destroy a referenced asset.
            try {
                var existing = db.findById(item.getId(),FileItem.class);
                if (existing != null && user.equals(existing.getUserId())
                        && item.getCloudinaryPublicId().equals(existing.getCloudinaryPublicId())) return existing;
                if (existing == null) cloud.deleteFile(item.getCloudinaryPublicId(),item.getCloudinaryType());
            } catch (RuntimeException cleanup) {
                log.error("Reconcile upload {} with asset {}", item.getId(),item.getCloudinaryPublicId());
            }
            if (failure instanceof ResponseStatusException rejected) throw rejected;
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Could not save upload",failure);
        }
    }

    public void rename(String user, String id, String name) {
        var item = folders.file(user,id);
        available(item.isDeleting());
        if (Boolean.TRUE.equals(item.getTrashed()))
            throw new ResponseStatusException(CONFLICT, "Restore before renaming");
        folders.parents(user,item.getAncestors());
        item.setName(folders.unique(user,item.getFolderId(),name,id));
        db.save(item);
    }

    public void change(String user, String id, boolean trashAction, boolean value) {
        var f = folders.file(user,id);
        available(f.isDeleting());
        folders.parents(user,f.getAncestors());
        if (trashAction) {
            if (Objects.equals(f.getTrashed(),value)) return;
            if (!value) folders.unique(user,f.getFolderId(),f.getName(),id);
            f.setTrashed(value);
            f.setTrashedAt(value ? Instant.now() : null);
        } else {
            if (Boolean.TRUE.equals(f.getTrashed())) throw new ResponseStatusException(CONFLICT);
            f.setFavorite(value);
        }
        db.save(f);
    }
}

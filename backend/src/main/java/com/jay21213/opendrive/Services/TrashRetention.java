package com.jay21213.opendrive.Services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.jay21213.opendrive.Entity.*;

import java.time.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
@Slf4j
public class TrashRetention {
    private final MongoTemplate db;
    private final OwnerLocks locks;
    private final DriveCleanupService cleanup;

    @org.springframework.beans.factory.annotation.Value("${drive.cleanup.enabled:false}")
    private boolean enabled;

    @Scheduled(cron="0 0 3 * * *",zone="UTC")
    public void scheduled() {
        if(enabled) sweep(Instant.now());
    }

    public void sweep(Instant now) {
        var cutoff = now.minus(Duration.ofDays(30));
        var expired = query(where("trashed").is(true).and("trashedAt").ne(null).lte(cutoff));
        for (var file : db.find(expired,FileItem.class))
            remove(file.getUserId(),file.getId(),FileItem.class,cutoff);
        for (var folder : db.find(expired,Folder.class))
            remove(folder.getUserId(),folder.getId(),Folder.class,cutoff);
    }

    private void remove(String user,String id,Class<?> type,Instant cutoff) {
        synchronized (locks.forUser(user)) {
            try {
                if (!db.exists(query(FolderService.owned(user,id).and("trashed").is(true)
                        .and("trashedAt").ne(null).lte(cutoff)),type)) return;
                if(type==Folder.class) cleanup.deleteFolder(user,id);
                else cleanup.deleteFile(user,id);
            } catch (RuntimeException failure) {
                log.warn("Cleanup of {} failed. Will retry on next sweep.",id);
            }
        }
    }
}

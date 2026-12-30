package com.jay21213.opendrive.Services;

import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.jay21213.opendrive.DTO.*;
import com.jay21213.opendrive.Entity.*;

import java.util.*;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;
import static org.springframework.http.HttpStatus.CONFLICT;

@Service
@RequiredArgsConstructor
public class DriveQueryService {
    private final MongoTemplate db;
    private final FolderService folders;
    public enum View { DIRECTORY, FAVORITES, TRASH, SEARCH, RECENT, STORAGE }

    public UserData usage(String user) {
        var account = FolderService.require(db.findById(user,User.class));
        var result = db.aggregate(newAggregation(match(where("userId").is(user)),
                group().sum("size").as("bytes")),FileItem.class,Document.class).getUniqueMappedResult();
        return new UserData(account.getTotalStorageLimit(), result == null ? 0L : ((Number)result.get("bytes")).longValue());
    }

    // Count active direct children in two grouped queries instead of maintaining mutable counters.
    private void count(Map<String,Integer> counts, String user, String key, Class<?> type) {
        if (counts.isEmpty()) return;
        var filter = where("userId").is(user).and("trashed").is(false).and(key).in(counts.keySet());
        db.aggregate(newAggregation(match(filter),group(key).count().as("n")),type,Document.class)
            .forEach(d -> counts.merge(d.getString("_id"),((Number)d.get("n")).intValue(),Integer::sum));
    }

    public DriveListResponse list(String user, String id, View view) {
        return list(user,id,view,"");
    }

    public DriveListResponse list(String user,String id,View view,String phrase) {
        var response = new DriveListResponse();
        response.setId(id);
        response.setAncestor(List.of());
        var dirs = where("userId").is(user).and("trashed").is(view == View.TRASH);
        var files = where("userId").is(user).and("trashed").is(view == View.TRASH);
        Map<String,String> names = new HashMap<>();
        if (view == View.DIRECTORY) {
            var current = folders.folder(user,id);
            response.setName(current.getName());
            if (Boolean.TRUE.equals(current.getTrashed()) || current.isDeleting())
                throw new ResponseStatusException(CONFLICT,"Restore the folder first");
            response.setAncestor(folders.parents(user,current.getAncestors()).stream()
                    .map(p -> new AncestorProjection(p.getId(),p.getName())).toList());
            // Directory entries share the breadcrumb we already loaded.
            response.getAncestor().forEach(a -> names.put(a.id(), a.name()));
            names.put(id, current.getName());
            dirs.and("parentFolderId").is(id);
            files.and("folderId").is(id);
        } else if (view != View.TRASH) {
            var hiddenQuery = query(where("userId").is(user).and("trashed").is(true));
            hiddenQuery.fields().include("_id");
            var hidden = db.find(hiddenQuery,Folder.class)
                    .stream().map(Folder::getId).toList();
            dirs.and("ancestors").nin(hidden).and("parentFolderId").ne(null);
            files.and("ancestors").nin(hidden);
            if (view == View.FAVORITES) {
                dirs.and("favorite").is(true);
                files.and("favorite").is(true);
            } else if (view == View.SEARCH) {
                if (phrase.length()>255) throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
                var filter = java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(phrase.strip()),java.util.regex.Pattern.CASE_INSENSITIVE);
                dirs.and("name").regex(filter);
                files.and("name").regex(filter);
            }
        }
        List<Folder> results = view == View.RECENT || view == View.STORAGE ? List.of() : db.find(query(dirs),Folder.class);
        var fileQuery = query(files);
        if (view == View.RECENT) fileQuery.with(org.springframework.data.domain.Sort.by("updatedAt").descending()).limit(30);
        var fileList = db.find(fileQuery,FileItem.class);
        Set<String> ids = new HashSet<>();
        results.forEach(f -> ids.addAll(f.getAncestors()));
        fileList.forEach(f -> ids.addAll(f.getAncestors()));
        names.put(user,"My files");
        ids.removeAll(names.keySet());
        if (!ids.isEmpty()) {
            var parents = query(where("userId").is(user).and("_id").in(ids));
            parents.fields().include("_id").include("name");
            db.find(parents,Folder.class).forEach(f -> names.put(f.getId(),f.getName()));
        }
        java.util.function.Function<List<String>,String> path = ancestors -> String.join(" / ",
                ancestors.stream().map(i -> names.getOrDefault(i,"…")).toList());
        Map<String,Integer> counts = new HashMap<>();
        results.forEach(f -> counts.put(f.getId(),0));
        count(counts,user,"parentFolderId",Folder.class);
        count(counts,user,"folderId",FileItem.class);
        response.setFolders(results.stream().map(f -> new FolderProjection(f.getId(),f.getName(),
                counts.get(f.getId()),f.getFavorite(),f.getCreatedAt(),f.getUpdatedAt(),f.getParentFolderId(),path.apply(f.getAncestors()),f.getTrashedAt())).toList());
        response.setFileItems(fileList.stream().map(f ->
                new FileItemProjection(f.getId(),f.getName(),f.getSize(),f.getCloudinaryUrl(),
                        f.getFavorite(),f.getMimeType(),f.getCreatedAt(),f.getUpdatedAt(),f.getFolderId(),path.apply(f.getAncestors()),f.getTrashedAt())).toList());
        return response;
    }
}

package com.jay21213.opendrive.Controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.jay21213.opendrive.Config.CustomUserDetails;
import com.jay21213.opendrive.DTO.*;
import com.jay21213.opendrive.Entity.*;
import com.jay21213.opendrive.Services.*;

import static com.jay21213.opendrive.Services.DriveQueryService.View.*;

import java.util.function.Function;
import java.util.stream.IntStream;

@RestController
@RequestMapping("/drive")
@RequiredArgsConstructor
public class DriveController {
    private final FileItemService files;
    private final FolderService folders;
    private final DriveQueryService reads;
    private final DriveCleanupService cleanup;
    private final MoveService moves;
    private final OwnerLocks locks;
    @org.springframework.beans.factory.annotation.Value("${drive.cleanup.enabled:false}")
    private boolean automatic;

    @GetMapping("/cleanup-policy")
    public boolean policy() { return automatic; }

    @GetMapping("/search")
    public DriveListResponse search(@RequestParam(defaultValue="") String q) {
        return reads.list(user(),user(),SEARCH,q);
    }
    @GetMapping("/recent")
    public DriveListResponse recent() { return reads.list(user(),user(),RECENT); }

    @GetMapping("/storage")
    public DriveListResponse storage() { return reads.list(user(),user(),STORAGE); }

    @PutMapping("/move")
    public void move(@RequestParam String id, @RequestParam boolean folder, @RequestParam String destination) {
        write(u -> { moves.move(u,id,folder,destination); return null; });
    }

    // Serialize conflicting writes within this single backend instance, including cloud calls.


    private String user() {
        return ((CustomUserDetails) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).getId();
    }

    private <T> T write(Function<String,T> operation) {
        String owner = user();
        synchronized (locks.forUser(owner)) {
            return operation.apply(owner);
        }
    }

    @PutMapping("/file/rename")
    public void renameFile(@RequestParam String fileId, @RequestParam String name) {
        write(u -> { files.rename(u,fileId,name); return null; });
    }

    @PutMapping("/folder/rename")
    public void renameFolder(@RequestParam String folderId, @RequestParam String name) {
        write(u -> { folders.rename(u,folderId,name); return null; });
    }

    @GetMapping("/ok")
    public String health() { return "ok"; }

    @GetMapping
    public DriveListResponse list(@RequestParam(required=false) String folderId) {
        return reads.list(user(),folderId == null || folderId.isBlank() ? user() : folderId,DIRECTORY);
    }

    @GetMapping("/favourite")
    public DriveListResponse favorites() { return reads.list(user(),user(),FAVORITES); }

    @GetMapping("/Trash")
    public DriveListResponse trash() { return reads.list(user(),user(),TRASH); }

    @GetMapping("/Size")
    public UserData size() { return reads.usage(user()); }

    @PostMapping
    public FileItem upload(@RequestParam String name, @RequestParam String folderId,
                           @RequestParam MultipartFile file) {
        return write(u -> files.upload(u,folderId,name,file));
    }

    @PostMapping("/create")
    public Folder create(@RequestParam String folderName, @RequestParam(required=false) String parentFolderId) {
        return write(u -> folders.createFolder(folderName,u,
                parentFolderId == null || parentFolderId.isBlank() ? u : parentFolderId,null));
    }

    @PutMapping("/folder/temp")
    public void trashFolder(@RequestParam String folderId,@RequestParam boolean isTemp) {
        write(u -> { folders.changeFolder(u,folderId,true,isTemp); return null; });
    }

    @PutMapping("/folder/favourite")
    public void starFolder(@RequestParam String folderId,@RequestParam boolean isfavourite) {
        write(u -> { folders.changeFolder(u,folderId,false,isfavourite); return null; });
    }

    @PutMapping("/file/temp")
    public void trashFile(@RequestParam String fileId,@RequestParam boolean isTemp) {
        write(u -> { files.change(u,fileId,true,isTemp); return null; });
    }

    @PutMapping("/file/favourite")
    public void starFile(@RequestParam String fileId,@RequestParam boolean isfavourite) {
        write(u -> { files.change(u,fileId,false,isfavourite); return null; });
    }

    @DeleteMapping("/file/delete")
    public boolean deleteFile(@RequestParam String fileId) { return write(u -> cleanup.deleteFile(u,fileId)); }

    @DeleteMapping("/folder/delete")
    public boolean deleteFolder(@RequestParam String folderId) { return write(u -> cleanup.deleteFolder(u,folderId)); }
}

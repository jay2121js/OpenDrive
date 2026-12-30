package com.jay21213.opendrive;

import de.bwaldvogel.mongo.MongoServer;
import de.bwaldvogel.mongo.backend.memory.MemoryBackend;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.jay21213.opendrive.Entity.*;
import com.jay21213.opendrive.Services.*;
import com.jay21213.opendrive.Utils.JwtUtil;

import java.util.*;

import static com.jay21213.opendrive.Services.DriveQueryService.View.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"drive.move.transactions=false","drive.cleanup.enabled=false","cloudinary.cloud-name=test","cloudinary.api-key=test","cloudinary.api-secret=test",
        "spring.security.oauth2.client.registration.google.client-id=test",
        "spring.security.oauth2.client.registration.google.client-secret=test",
        "jwt.secret=testing-only-0000000000000000000000000000000","spring.data.mongodb.database=drive_test",
        "Frontend_URI=http://localhost:5173","logging.level.root=WARN"})
@AutoConfigureMockMvc
class OpenDriveApplicationTests {
    static final MongoServer mongo = new MongoServer(new MemoryBackend());
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        String uri = mongo.bindAndGetConnectionString();
        properties.add("spring.data.mongodb.uri", () -> uri);
    }
    @AfterAll static void stop() { mongo.shutdownNow(); }

    @Autowired MongoTemplate db;
    @Autowired FolderService folders;
    @Autowired FileItemService files;
    @Autowired DriveQueryService reads;
    @Autowired DriveCleanupService cleanup;
    @Autowired MockMvc mvc;
    @Autowired JwtUtil jwt;
    @MockBean CloudinaryService cloud;
    String a,b,dir,token;
    MockMultipartFile data = new MockMultipartFile("file","x.txt","text/plain",new byte[]{1,2,3});

    String account() {
        var u = db.insert(User.builder().email(UUID.randomUUID()+"@example.org").build());
        folders.createFolder("root",u.getId(),null,u.getId());
        return u.getId();
    }

    @BeforeEach void setup() {
        a = account();
        b = account();
        token = "Bearer "+jwt.generateToken(db.findById(a,User.class).getEmail());
        dir = folders.createFolder("docs",a,a,null).getId();
        when(cloud.uploadFile(any())).thenAnswer(call -> Map.of("public_id",UUID.randomUUID().toString(),
                "resource_type","raw","size","3","secure_url","https://example.org/test"));
    }

    @MockBean org.springframework.web.client.RestTemplate google;

    @Test void signInReturnsProfileForNewAndReturningUsers() throws Exception {
        String email = UUID.randomUUID()+"@example.org";
        when(google.postForEntity(anyString(),any(),eq(Map.class)))
            .thenReturn(org.springframework.http.ResponseEntity.ok(Map.of("id_token","test-token")));
        when(google.getForEntity(anyString(),eq(Map.class)))
            .thenReturn(org.springframework.http.ResponseEntity.ok(Map.of("email",email,"name","Test User",
                "picture","https://example.org/avatar","aud","test","email_verified",true)));
        for (int expected : new int[]{201,200}) {
            mvc.perform(post("/google/signin").param("code","mock").header("Origin","http://localhost:5173"))
                .andExpect(status().is(expected))
                .andExpect(jsonPath("$.username").value(email))
                .andExpect(jsonPath("$.name").value("Test User"))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.password").doesNotExist());
        }
    }

    @Test void apiBoundary() throws Exception {
        mvc.perform(get("/drive/ok")).andExpect(status().isOk());
        mvc.perform(get("/drive")).andExpect(status().isUnauthorized());
        mvc.perform(get("/drive").header("Authorization",token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.folders[0].name").value("docs"));
        mvc.perform(get("/drive").param("folderId",b).header("Authorization",token)).andExpect(status().isNotFound());
        mvc.perform(put("/drive/folder/temp").param("folderId",b).param("isTemp","true")
                .header("Authorization",token)).andExpect(status().isNotFound());
        mvc.perform(post("/drive/create").header("Origin","https://wrong.example").header("Authorization",token)
                .param("folderName","x")).andExpect(status().isForbidden());
    }

    @Test void foreignMutationsAndRootAreRejected() {
        var id = files.upload(a,dir,"x",data).getId();
        files.change(a,id,true,true);
        assertThrows(ResponseStatusException.class, () -> cleanup.deleteFile(b,id));
        assertThrows(ResponseStatusException.class, () -> files.change(b,id,false,true));
        assertThrows(ResponseStatusException.class, () -> files.change(b,id,true,false));
        assertThrows(ResponseStatusException.class, () -> folders.createFolder("x",b,dir,null));
        assertThrows(ResponseStatusException.class, () -> files.upload(b,dir,"x",data));
        assertThrows(ResponseStatusException.class, () -> folders.changeFolder(a,a,true,true));
        assertThrows(ResponseStatusException.class, () -> cleanup.deleteFolder(a,a));
        assertThrows(ResponseStatusException.class, () -> cleanup.deleteFolder(a,dir));
        verify(cloud,never()).deleteFile(any(),any());
    }

    @Test void trashPreservesBytesAndRepeatedRestoreDoesNotInflateCounts() {
        var id = files.upload(a,dir,"x",data).getId();
        assertThrows(ResponseStatusException.class, () -> cleanup.deleteFile(a,id));
        for (boolean trash : new boolean[]{true,true,false,false,true}) {
            files.change(a,id,true,trash);
            assertEquals(trash ? 0 : 1,reads.list(a,a,DIRECTORY).getFolders().getFirst().items());
            assertEquals(3,reads.usage(a).usedStorage());
        }
        cleanup.deleteFile(a,id);
        assertEquals(0,reads.usage(a).usedStorage());
    }

    @Test void parentTrashHidesFavoritesAndBlocksWrites() {
        var id = files.upload(a,dir,"x",data).getId();
        files.change(a,id,false,true);
        assertEquals(1,reads.list(a,a,FAVORITES).getFileItems().size());
        folders.changeFolder(a,dir,true,true);
        assertTrue(reads.list(a,a,FAVORITES).getFileItems().isEmpty());
        assertThrows(ResponseStatusException.class, () -> files.upload(a,dir,"y",data));
        folders.changeFolder(a,dir,true,false);
        assertEquals(1,reads.list(a,a,FAVORITES).getFileItems().size());
    }

    @Test void partialDeleteCanResumeWithoutRemovingOtherUsersFiles() {
        var child = folders.createFolder("nested",a,dir,null).getId();
        files.upload(a,child,"x",data);
        files.upload(a,dir,"y",data);
        files.upload(b,b,"z",data);
        folders.changeFolder(a,dir,true,true);
        doNothing().doThrow(new ResponseStatusException(BAD_GATEWAY)).doNothing()
                .when(cloud).deleteFile(any(),any());
        assertThrows(ResponseStatusException.class, () -> cleanup.deleteFolder(a,dir));
        assertEquals(3,reads.usage(a).usedStorage());
        assertThrows(ResponseStatusException.class, () -> folders.changeFolder(a,dir,true,false));
        cleanup.deleteFolder(a,dir);
        assertNull(db.findById(child,Folder.class));
        assertEquals(0,reads.usage(a).usedStorage());
        assertEquals(3,reads.usage(b).usedStorage());
        verify(cloud,times(3)).deleteFile(any(),any());
    }

    @Test void failedUploadLeavesNoCountOrUsage() {
        when(cloud.uploadFile(any())).thenThrow(new ResponseStatusException(BAD_GATEWAY));
        assertThrows(ResponseStatusException.class, () -> files.upload(a,dir,"x",data));
        assertEquals(0,reads.usage(a).usedStorage());
        assertEquals(0,reads.list(a,a,DIRECTORY).getFolders().getFirst().items());
    }

    @Test void failedMetadataInsertCompensatesCloudUpload() {
        var broken = mock(MongoTemplate.class);
        when(broken.insert(any(FileItem.class))).thenThrow(new IllegalStateException());
        var service = new FileItemService(broken,folders,cloud,reads);
        assertThrows(ResponseStatusException.class, () -> service.upload(a,dir,"x",data));
        verify(cloud).deleteFile(anyString(),eq("raw"));
    }
    @Test void cookieWritesRequireTrustedOrigin() throws Exception {
        var cookie = new jakarta.servlet.http.Cookie("jwt",token.substring(7));
        mvc.perform(post("/drive/create").cookie(cookie).param("folderName","new"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/drive/create").cookie(cookie).header("Origin","http://localhost:5173")
                .param("folderName","new")).andExpect(status().isOk())
                .andExpect(jsonPath("$.parentFolderId").value(a));
    }

    @Test void cloudRetryAcceptsMissingAssetsButRejectsOtherFailures() throws Exception {
        var client = mock(com.cloudinary.Cloudinary.class);
        var uploader = mock(com.cloudinary.Uploader.class);
        when(client.uploader()).thenReturn(uploader);
        when(uploader.destroy(eq("asset"),anyMap())).thenReturn(Map.of("result","not found"))
                .thenReturn(Map.of("result","failed"));
        var adapter = new CloudinaryService(client);
        adapter.deleteFile("asset","raw");
        assertThrows(ResponseStatusException.class, () -> adapter.deleteFile("asset","raw"));
    }

    @Test void stagedUploadIsRemovedAfterCloudReturns() throws Exception {
        var client = mock(com.cloudinary.Cloudinary.class);
        var uploader = mock(com.cloudinary.Uploader.class);
        when(client.uploader()).thenReturn(uploader);
        var path = new java.util.concurrent.atomic.AtomicReference<java.io.File>();
        when(uploader.upload(any(java.io.File.class),anyMap())).thenAnswer(call -> {
            java.io.File staged = call.getArgument(0);
            path.set(staged);
            assertEquals(3,staged.length());
            return Map.of("public_id","asset","resource_type","raw","bytes",3,"secure_url","https://example.org/file");
        });
        assertEquals("3",new CloudinaryService(client).uploadFile(data).get("size"));
        assertFalse(path.get().exists());
    }
    private void limit(long bytes) {
        var account = db.findById(a,User.class);
        account.setTotalStorageLimit(bytes);
        db.save(account);
    }

    @Test void quotaIncludesTrashUntilPurgeAndAcceptsExactFit() {
        limit(3);
        var id = files.upload(a,dir,"x",data).getId();
        files.change(a,id,true,true);
        var rejected = assertThrows(ResponseStatusException.class, () -> files.upload(a,dir,"y",data));
        assertEquals(409,rejected.getStatusCode().value());
        verify(cloud,times(1)).uploadFile(any());
        cleanup.deleteFile(a,id);
        files.upload(a,dir,"y",data);
        assertEquals(3,reads.usage(a).usedStorage());
    }

    @Test void largerProviderResultIsRemoved() {
        limit(3);
        when(cloud.uploadFile(any())).thenReturn(Map.of("public_id","large","resource_type","raw",
                "size","4","secure_url","https://example.org/large"));
        assertEquals(409,assertThrows(ResponseStatusException.class,
                () -> files.upload(a,dir,"x",data)).getStatusCode().value());
        verify(cloud).deleteFile("large","raw");
        assertEquals(0,reads.usage(a).usedStorage());
    }

    @Test void renameKeepsHierarchyAssetAndUsage() throws Exception {
        var original = files.upload(a,dir,"x.txt",data);
        mvc.perform(put("/drive/folder/rename").header("Authorization",token)
                .param("folderId",dir).param("name","  Design & code  ")).andExpect(status().isOk());
        mvc.perform(put("/drive/file/rename").header("Authorization",token)
                .param("fileId",original.getId()).param("name","final.txt")).andExpect(status().isOk());
        assertEquals("Design & code",db.findById(dir,Folder.class).getName());
        assertEquals("Design & code",reads.list(a,dir,DIRECTORY).getName());
        var now = db.findById(original.getId(),FileItem.class);
        assertEquals("final.txt",now.getName());
        assertEquals(dir,now.getFolderId());
        assertEquals(original.getCloudinaryPublicId(),now.getCloudinaryPublicId());
        assertEquals(3,reads.usage(a).usedStorage());
    }

    @Test void rejectInvalidForeignRootAndTrashedRenames() {
        var id = files.upload(a,dir,"x",data).getId();
        for (String invalid : List.of("  ","..","bad/path","a".repeat(256)))
            assertThrows(ResponseStatusException.class, () -> files.rename(a,id,invalid));
        assertThrows(ResponseStatusException.class, () -> folders.rename(a,a,"new"));
        assertThrows(ResponseStatusException.class, () -> folders.rename(b,dir,"new"));
        assertThrows(ResponseStatusException.class, () -> files.rename(b,id,"new"));
        folders.changeFolder(a,dir,true,true);
        assertThrows(ResponseStatusException.class, () -> files.rename(a,id,"new"));
        assertThrows(ResponseStatusException.class, () -> folders.rename(a,dir,"new"));
    }
    @Autowired MoveService moves;
    @Autowired TrashRetention retention;

    @Test void movesRewriteNestedPathsAndPreventCycles() {
        var nested=folders.createFolder("inner",a,dir,null).getId();
        var destination=folders.createFolder("next",a,a,null).getId();
        var f=files.upload(a,nested,"x",data);
        assertThrows(ResponseStatusException.class,()->moves.move(a,dir,true,nested));
        assertThrows(ResponseStatusException.class,()->moves.move(a,dir,true,b));
        assertThrows(ResponseStatusException.class,()->moves.move(b,f.getId(),false,b));
        moves.move(a,dir,true,destination);
        assertEquals(List.of(a,destination,dir,nested),db.findById(f.getId(),FileItem.class).getAncestors());
        assertEquals(List.of(a,destination,dir),db.findById(nested,Folder.class).getAncestors());
        moves.move(a,f.getId(),false,a);
        assertEquals(List.of(a),db.findById(f.getId(),FileItem.class).getAncestors());
        verify(cloud,never()).deleteFile(any(),any());
    }

    @Test void duplicatesCannotOverwriteOnCreateMoveOrRestore() {
        var f=files.upload(a,dir,"spec.pdf",data);
        assertThrows(ResponseStatusException.class,()->files.upload(a,dir,"SPEC.pdf",data));
        assertThrows(ResponseStatusException.class,()->folders.createFolder(" docs ",a,a,null));
        folders.createFolder("spec.pdf",a,a,null);
        assertThrows(ResponseStatusException.class,()->moves.move(a,f.getId(),false,a));
        files.change(a,f.getId(),true,true);
        files.upload(a,dir,"spec.pdf",data);
        assertThrows(ResponseStatusException.class,()->files.change(a,f.getId(),true,false));
    }

    @Test void directoryPathsReuseBreadcrumbs() {
        var nested = folders.createFolder("nested",a,dir,null);
        files.upload(a,nested.getId(),"note.txt",data);
        var page = reads.list(a,nested.getId(),DIRECTORY);
        assertEquals("My files / docs / nested",page.getFileItems().getFirst().location());
        assertEquals("My files",reads.list(a,a,DIRECTORY).getFolders().getFirst().location());
    }

    @Test void globalResultsStayPrivateAndRespectTrashedAncestors() {
        files.upload(a,dir,"A[1].pdf",data);
        files.upload(b,b,"A[1].pdf",data);
        var found=reads.list(a,a,SEARCH,"a[1]");
        assertEquals(1,found.getFileItems().size());
        assertEquals("My files / docs",found.getFileItems().getFirst().location());
        assertEquals(1,reads.list(a,a,RECENT).getFileItems().size());
        folders.changeFolder(a,dir,true,true);
        assertTrue(reads.list(a,a,SEARCH,"a").getFileItems().isEmpty());
        assertTrue(reads.list(a,a,RECENT).getFileItems().isEmpty());
    }

    @Test void retentionSkipsLiveAndRestoredFiles() {
        var old=files.upload(a,dir,"old",data);
        var saved=files.upload(a,a,"saved",data);
        files.change(a,saved.getId(),true,true);
        files.change(a,saved.getId(),true,false);
        folders.changeFolder(a,dir,true,true);
        var now=java.time.Instant.now();
        retention.sweep(now.plus(java.time.Duration.ofDays(29)));
        assertNotNull(db.findById(dir,Folder.class));
        retention.sweep(now.plus(java.time.Duration.ofDays(31)));
        assertNull(db.findById(old.getId(),FileItem.class));
        assertNotNull(db.findById(saved.getId(),FileItem.class));
    }
    @Test void readsMetadataFromOriginalPackage() {
        var uploaded = files.upload(a,dir,"legacy.txt",data);
        for (var type : List.of(User.class, Folder.class, FileItem.class)) {
            String id = type == User.class ? a : type == Folder.class ? dir : uploaded.getId();
            db.updateFirst(org.springframework.data.mongodb.core.query.Query.query(
                org.springframework.data.mongodb.core.query.Criteria.where("_id").is(id)),
                org.springframework.data.mongodb.core.query.Update.update("_class",
                    "com.jay21213.googledrivebd.Entity." + type.getSimpleName()), type);
        }
        assertEquals(3, reads.usage(a).usedStorage());
        assertEquals("legacy.txt", reads.list(a,dir,DIRECTORY).getFileItems().getFirst().name());
    }
}

package com.jay21213.opendrive.Services;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

@Slf4j
@Service
@RequiredArgsConstructor
public class CloudinaryService {
    private final Cloudinary cloudinary;

    public Map<String,String> uploadFile(MultipartFile file) {
        Path staging = null;
        try {
            staging = Files.createTempFile("drive-", ".tmp");
            file.transferTo(staging);
            var result = cloudinary.uploader().upload(staging.toFile(), ObjectUtils.asMap("resource_type","auto"));
            return Map.of("public_id",result.get("public_id").toString(),
                    "secure_url",result.get("secure_url").toString(),
                    "resource_type",result.get("resource_type").toString(),
                    "size",result.get("bytes").toString());
        } catch (Exception e) {
            throw new ResponseStatusException(BAD_GATEWAY,"Upload failed",e);
        } finally {
            if (staging != null) {
                try { Files.deleteIfExists(staging); }
                catch (IOException ex) { log.warn("Could not remove upload staging file"); }
            }
        }
    }

    public void deleteFile(String publicId, String resourceType) {
        try {
            var result = cloudinary.uploader().destroy(publicId,
                    ObjectUtils.asMap("resource_type",resourceType,"invalidate",true));
            if (!"ok".equals(result.get("result")) && !"not found".equals(result.get("result")))
                throw new IOException("Cloud deletion rejected");
        } catch (Exception e) {
            throw new ResponseStatusException(BAD_GATEWAY,"Delete interrupted. Retry from Trash",e);
        }
    }
}

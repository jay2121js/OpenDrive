package com.jay21213.opendrive.DTO;
import java.time.Instant;
public record FileItemProjection(String id, String name, Long size, String cloudinaryUrl,
                                 Boolean favorite, String mimeType, Instant createdAt, Instant updatedAt, String parentId, String location, Instant trashedAt) {}

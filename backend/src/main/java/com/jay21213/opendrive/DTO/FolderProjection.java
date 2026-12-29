package com.jay21213.opendrive.DTO;
import java.time.Instant;
public record FolderProjection(String id, String name, int items, Boolean favorite,
                               Instant createdAt, Instant updatedAt, String parentId, String location, Instant trashedAt) {}

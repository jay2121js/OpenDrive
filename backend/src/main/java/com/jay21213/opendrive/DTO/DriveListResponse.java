package com.jay21213.opendrive.DTO;

import lombok.Data;

import java.util.List;

@Data
public class DriveListResponse {
    List<FolderProjection> folders;
    private List<FileItemProjection> fileItems;
    private List<AncestorProjection> ancestor;
    private String id;
    private String name;

    // getters / setters
}

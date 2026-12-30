package com.jay21213.opendrive.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class UserAuthReponse {
    private String username;
    private String avatar;
    private String error;

    private String id;
    private String name;

    public UserAuthReponse(String username, String avatar, String error) {
        this(username, avatar, error, null, null);
    }

    public UserAuthReponse(String email, String profilePictureUrl) {
        this.username = email;
        this.avatar = profilePictureUrl;

    }

}
package com.jay21213.opendrive.Services;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.jay21213.opendrive.Entity.User;
import com.jay21213.opendrive.reprository.UserRepository;

@Service
public class UserService  {

    @Autowired
    private UserRepository userRepository;


    public User getUser(String email){
       return userRepository.findByEmail(email);
    }
    public User getUserById(String id){
       return userRepository.findById(id).get();
    }

    public User saveUser (User user){
        return userRepository.save(user);
    }

}

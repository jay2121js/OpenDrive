package com.jay21213.opendrive.reprository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.stereotype.Repository;

import com.jay21213.opendrive.Entity.User;



@Repository
public interface UserRepository extends MongoRepository<User, String>  {

        User findByEmail(String email);


}

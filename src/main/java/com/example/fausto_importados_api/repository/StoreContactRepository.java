package com.example.fausto_importados_api.repository;

import com.example.fausto_importados_api.model.StoreContact;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StoreContactRepository extends JpaRepository<StoreContact, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from StoreContact c where c.id = :id")
    Optional<StoreContact> findByIdForUpdate(@Param("id") Integer id);
}

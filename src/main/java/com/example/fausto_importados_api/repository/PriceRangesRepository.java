package com.example.fausto_importados_api.repository;

import com.example.fausto_importados_api.model.PriceRanges;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PriceRangesRepository extends JpaRepository<PriceRanges, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PriceRanges r where r.id = :id")
    Optional<PriceRanges> findByIdForUpdate(@Param("id") Integer id);
}

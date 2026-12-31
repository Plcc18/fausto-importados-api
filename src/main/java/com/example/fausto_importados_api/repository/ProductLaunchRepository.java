package com.example.fausto_importados_api.repository;

import com.example.fausto_importados_api.model.ProductLaunch;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductLaunchRepository extends JpaRepository<ProductLaunch, UUID> {

    /** Com os produtos, da mais nova para a mais antiga. */
    @Query("select distinct l from ProductLaunch l left join fetch l.productIds order by l.createdAt desc, l.id")
    List<ProductLaunch> findAllNewestFirst();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from ProductLaunch l where l.id = :id")
    Optional<ProductLaunch> findByIdForUpdate(@Param("id") UUID id);
}

package com.example.fausto_importados_api.repository;

import com.example.fausto_importados_api.model.Order;
import com.example.fausto_importados_api.model.enums.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrderRepository extends JpaRepository<Order, UUID> {

    /** Trava o pedido: concluir e cancelar o mesmo pedido acontecem um de cada vez. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") UUID id);

    /**
     * IDs dos produtos ativos por unidades vendidas, do mais vendido ao menos. Não olha os {@code hiddenFrom*}: eles só
     * escondem o pedido das telas do painel. O id desempata, para a ordem não mudar sozinha entre duas consultas.
     */
    @Query("""
            select i.productId from OrderItem i
            where i.order.status = :status and i.order.createdAt >= :from
              and exists (select 1 from Product p where p.id = i.productId and p.active = true)
            group by i.productId
            order by sum(i.quantity) desc, i.productId
            """)
    List<UUID> findBestSellers(@Param("status") OrderStatus status, @Param("from") LocalDateTime from, Pageable limit);

    // All orders sorted by date (notifications panel — shows all statuses, not filtered by hidden)
    List<Order> findAllByOrderByCreatedAtDesc();

    // Orders by status, excluding those hidden from panel (only used for stats — items not needed)
    List<Order> findByStatusAndHiddenFromPanelFalseOrderByCreatedAtDesc(OrderStatus status);

    // Orders by status, excluding those hidden from report — mapped to DTOs with items, evita N+1
    @EntityGraph(attributePaths = "items")
    List<Order> findByStatusAndHiddenFromReportFalseOrderByCreatedAtDesc(OrderStatus status);

    // For notifications: all statuses, not filtered by hidden
    List<Order> findByStatusOrderByCreatedAtDesc(OrderStatus status);

    // For the notification panel — exclude archived files. Mapeado com items, evita N+1
    @EntityGraph(attributePaths = "items")
    List<Order> findByHiddenFromNotificationsFalseOrderByCreatedAtDesc();

    // Mapeado com items, evita N+1
    @EntityGraph(attributePaths = "items")
    List<Order> findByStatusAndHiddenFromNotificationsFalseOrderByCreatedAtDesc(OrderStatus status);

    @Modifying
    @Transactional
    @Query("UPDATE Order o SET o.hiddenFromNotifications = true WHERE o.status IN ('COMPLETED', 'CANCELLED')")
    void hideCompletedAndCancelledFromNotifications();

    void deleteByStatusIn(List<OrderStatus> statuses);

    // Hide from panel (reset-sales)
    @Modifying
    @Transactional
    @Query("UPDATE Order o SET o.hiddenFromPanel = true WHERE o.status = 'COMPLETED' AND o.hiddenFromPanel = false")
    void hideCompletedFromPanel();

    // Hide from report (reset-report)
    @Modifying
    @Transactional
    @Query("UPDATE Order o SET o.hiddenFromReport = true WHERE o.status = 'COMPLETED' AND o.hiddenFromReport = false")
    void hideCompletedFromReport();
}
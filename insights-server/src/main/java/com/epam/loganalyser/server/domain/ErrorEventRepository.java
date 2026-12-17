package com.epam.loganalyser.server.domain;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ErrorEventRepository extends JpaRepository<ErrorEvent, Long> {

    List<ErrorEvent> findTop10ByFingerprintOrderByOccurredAtDesc(String fingerprint);

    Optional<ErrorEvent> findFirstByFingerprintOrderByOccurredAtDesc(String fingerprint);

    /**
     * Groups with an event whose stack trace has a frame for {@code frame}. The frame must be followed by the
     * opening parenthesis of its source location, so {@code com.shop.Cart.total} does not match
     * {@code com.shop.Cart.totalPrice}.
     *
     * @param frame {@code package.Class.method}, as plain text; {@code %}, {@code _} and {@code \} must already
     *              be escaped with {@code \}
     */
    @Query("""
            select distinct e.fingerprint from ErrorEvent e
            where e.stackTrace like concat('%', :frame, '(%') escape '\\'
            """)
    List<String> findFingerprintsWithFrame(@Param("frame") String frame, Pageable page);
}

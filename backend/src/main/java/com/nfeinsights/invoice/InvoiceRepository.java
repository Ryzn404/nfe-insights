package com.nfeinsights.invoice;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    boolean existsByAccessKey(String accessKey);

    @EntityGraph(attributePaths = "items")
    Optional<Invoice> findWithItemsById(Long id);
}

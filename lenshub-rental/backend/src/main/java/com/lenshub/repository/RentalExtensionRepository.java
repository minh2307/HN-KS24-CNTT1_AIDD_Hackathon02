package com.lenshub.repository;

import com.lenshub.model.RentalExtension;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RentalExtensionRepository extends JpaRepository<RentalExtension, Long> {
  List<RentalExtension> findByRentalIdOrderByIdAsc(Long rentalId);
}

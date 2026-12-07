package com.smartgrocery.repository;

import com.smartgrocery.entity.StoreSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StoreSettingRepository extends JpaRepository<StoreSetting, Long> {

    Optional<StoreSetting> findFirstByOrderByIdAsc();
}

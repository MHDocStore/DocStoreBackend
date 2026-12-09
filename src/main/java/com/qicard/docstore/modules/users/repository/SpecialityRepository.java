package com.qicard.docstore.modules.users.repository;

import com.qicard.docstore.modules.users.entity.Speciality;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SpecialityRepository extends JpaRepository<Speciality, UUID> {

    Optional<Speciality> findByNameEnIgnoreCase(String nameEn);

    Optional<Speciality> findByNameAr(String nameAr);

    Optional<Speciality> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, UUID id);

    boolean existsByNameEnIgnoreCase(String nameEn);

    boolean existsByNameAr(String nameAr);

    boolean existsByNameEnIgnoreCaseAndIdNot(String nameEn, UUID id);

    boolean existsByNameArAndIdNot(String nameAr, UUID id);

    List<Speciality> findByIsActiveTrueOrderByCodeAsc();

    List<Speciality> findAllByOrderByCodeAsc();

    Optional<Speciality> findByCodeIgnoreCase(String code);

    List<Speciality> findByCodeContainingIgnoreCase(String code);

}
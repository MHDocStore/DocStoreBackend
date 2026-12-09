package com.qicard.docstore.modules.auth.repository;

import com.qicard.docstore.modules.auth.entity.DoctorRegisterOtp;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface DoctorRegisterOtpRepository extends JpaRepository<DoctorRegisterOtp, UUID> {
    Optional<DoctorRegisterOtp> findBySessionTokenHash(String sessionHash);

    void deleteByPhone(String phone);

}

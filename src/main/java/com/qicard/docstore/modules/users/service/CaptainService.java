// CaptainService.java
package com.qicard.docstore.modules.users.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.common.utils.TranslationCacheManager;
import com.qicard.docstore.modules.users.dto.CaptainDTO;
import com.qicard.docstore.modules.users.entity.Captain;
import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.users.repository.CaptainRepository;
import com.qicard.docstore.modules.users.repository.MerchantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class CaptainService {

    private final CaptainRepository captainRepository;
    private final MerchantRepository merchantRepository;
    private final TranslationCacheManager translationCacheManager;

    /**
     * Add a new captain
     * If merchant ID is provided, associate the captain with that merchant
     */
    @Transactional
    public Captain addCaptain(CaptainDTO captainDTO, String lang) {
        log.info("Adding new captain with phone: {}", captainDTO.getPhone());

        // Check if captain with this phone already exists
        if (captainRepository.existsByPhone(captainDTO.getPhone())) {
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.PHONE_ALREADY_REGISTERED,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.PHONE_ALREADY_REGISTERED, lang)
            );
        }

        // Create and save the captain
        Captain captain = new Captain();
        captain.setName(captainDTO.getName());
        captain.setPhone(captainDTO.getPhone());

        Captain savedCaptain = captainRepository.save(captain);
        log.info("Captain saved with phone: {}", savedCaptain.getPhone());

        // If merchant ID is provided, associate the captain with the merchant
        if (captainDTO.getMerchantId() != null) {
            assignCaptainToMerchant(savedCaptain, captainDTO.getMerchantId(), lang);
        }

        return savedCaptain;
    }

    /**
     * Get all captains
     */
    public List<Captain> getAllCaptains() {
        log.debug("Fetching all captains");
        return captainRepository.findAll();
    }

    /**
     * Get all captains associated with a specific merchant
     */
    public List<Captain> getCaptainsByMerchantId(UUID merchantId, String lang) {
        log.debug("Fetching captains for merchant ID: {}", merchantId);

        // Verify merchant exists
        if (!merchantRepository.existsById(merchantId)) {
            throw new DocStoreException(
                    HttpStatus.NOT_FOUND,
                    ApiErrorCodes.MERCHANT_NOT_FOUND,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.MERCHANT_NOT_FOUND, lang)
            );
        }

        return captainRepository.findCaptainsByMerchantId(merchantId);
    }

    /**
     * Get a captain by phone
     */
    public Captain getCaptainByPhone(String phone, String lang) {
        log.debug("Fetching captain by phone: {}", phone);
        return captainRepository.findByPhone(phone)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        translationCacheManager.getCommonTranslationValue(ApiErrorCodes.NOT_FOUND, lang)
                ));
    }



    /**
     * Assign a captain to a merchant
     */
    @Transactional
    public void assignCaptainToMerchant(Captain captain, UUID merchantId, String lang) {
        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.MERCHANT_NOT_FOUND,
                        translationCacheManager.getCommonTranslationValue(ApiErrorCodes.MERCHANT_NOT_FOUND, lang)
                ));

        // Check if captain is already assigned to this merchant
        if (merchant.hasCaptain(captain.getPhone())) {
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.CAPTAIN_ALREADY_ASSIGNED,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.CAPTAIN_ALREADY_ASSIGNED, lang)
            );
        }

        // Add to merchant
        merchant.addCaptain(captain);
        merchantRepository.save(merchant);
        log.info("Captain {} assigned to merchant {} successfully", captain.getPhone(), merchantId);
    }

}
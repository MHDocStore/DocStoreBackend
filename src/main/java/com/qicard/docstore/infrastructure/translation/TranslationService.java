package com.qicard.docstore.infrastructure.translation;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.common.utils.TranslationCacheManager;
import com.qicard.docstore.infrastructure.translation.TranslationClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;


@Slf4j
@Service
@RequiredArgsConstructor
public class TranslationService {

    private final TranslationClient translationClient;
    private final TranslationCacheManager translationCacheManager; // your existing class

    public TranslateResponse translate(TranslateRequest req, String lang) {
        try {
//            return new TranslateResponse(req.getTexts());
            return new TranslateResponse(
                    translationClient.translate(req.getTexts(), req.getSource(), req.getTarget()));
        } catch (Exception e) {
            log.error("Translation provider failed", e);
            throw new DocStoreException(
                    HttpStatus.BAD_GATEWAY,
                    ApiErrorCodes.TRANSLATION_FAILED,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.TRANSLATION_FAILED, lang)
            );
        }
    }
}

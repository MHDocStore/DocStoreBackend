package com.qicard.docstore.infrastructure.translation;

import java.util.List;

/** Swappable translation provider (Google today, anything else later). */
public interface TranslationClient {
    List<String> translate(List<String> texts, String source, String target);
}
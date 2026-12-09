package com.qicard.docstore.infrastructure.translation;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
public class GoogleTranslationClient implements TranslationClient {

    private final RestClient restClient;
    private final String apiKey;

    public GoogleTranslationClient(
            RestClient.Builder builder,
            @Value("${translation.google.base-url}") String baseUrl,
            @Value("${translation.google.api-key}") String apiKey) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.apiKey = apiKey;
    }

    private record Request(List<String> q, String source, String target, String format) {}
    private record Response(Data data) {}
    private record Data(List<Translation> translations) {}
    private record Translation(String translatedText) {}

    @Override
    public List<String> translate(List<String> texts, String source, String target) {
        Response response = restClient.post()
                .uri(uri -> uri.path("/language/translate/v2").queryParam("key", apiKey).build())
                .body(new Request(texts, source, target, "text")) // "text" => no HTML-escaped output
                .retrieve()
                .body(Response.class);

        if (response == null || response.data() == null
                || response.data().translations() == null
                || response.data().translations().size() != texts.size()) {
            throw new IllegalStateException("Unexpected translation response");
        }
        return response.data().translations().stream().map(Translation::translatedText).toList();
    }
}

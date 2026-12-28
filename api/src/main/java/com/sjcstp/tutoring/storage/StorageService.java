package com.sjcstp.tutoring.storage;

import com.sjcstp.tutoring.config.AppProperties;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ContentDisposition;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** S3 호환 저장소. 버킷은 비공개이고, 조회는 유효 시간이 짧은 presigned URL 로만 한다. */
@Slf4j
@Service
public class StorageService implements AutoCloseable {
    private final AppProperties.Storage storage;
    private final S3Client client;
    private final S3Presigner presigner;

    public StorageService(AppProperties properties) {
        this.storage = properties.storage();
        var credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create(storage.accessKey(), storage.secretKey()));
        var region = Region.of(storage.region());
        this.client = S3Client.builder()
                .endpointOverride(storage.endpoint()).region(region).credentialsProvider(credentials)
                .forcePathStyle(true)
                // AWS 가 아닌 저장소는 SDK 가 기본으로 붙이는 체크섬을 모를 수 있다
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .build();
        this.presigner = S3Presigner.builder()
                .endpointOverride(storage.endpoint()).region(region).credentialsProvider(credentials)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    public void put(String key, byte[] body, String contentType) {
        put(key, RequestBody.fromBytes(body), contentType);
    }

    public void put(String key, InputStream body, long size, String contentType) {
        put(key, RequestBody.fromInputStream(body, size), contentType);
    }

    private void put(String key, RequestBody body, String contentType) {
        client.putObject(b -> b.bucket(storage.bucket()).key(key).contentType(contentType), body);
    }

    /** 수명주기 정책으로 지워졌거나 읽을 수 없으면 빈 값. 파일 하나 때문에 화면이나 보고서가 막히지 않게 한다. */
    public Optional<byte[]> find(String key) {
        try {
            return Optional.of(client.getObjectAsBytes(b -> b.bucket(storage.bucket()).key(key)).asByteArray());
        } catch (SdkException e) {
            log.warn("저장소에서 읽지 못함: key={}, {}", key, e.getMessage());
            return Optional.empty();
        }
    }

    /** DB 는 이미 바뀐 뒤이므로 실패해도 넘어간다. 남은 파일은 수명주기 정책이 지운다. */
    public void deleteQuietly(Collection<String> keys) {
        for (var key : keys) {
            try {
                client.deleteObject(b -> b.bucket(storage.bucket()).key(key));
            } catch (SdkException e) {
                log.warn("저장소에서 지우지 못함: key={}, {}", key, e.getMessage());
            }
        }
    }

    public String viewUrl(String key) {
        return url(key, null);
    }

    /** 올린 파일이 브라우저에서 실행되지 않고 항상 내려받아지는 주소 */
    public String downloadUrl(String key, String fileName) {
        return url(key, ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString());
    }

    private String url(String key, String disposition) {
        return presigner.presignGetObject(p -> p
                .signatureDuration(storage.presignedTtl())
                .getObjectRequest(g -> g.bucket(storage.bucket()).key(key).responseContentDisposition(disposition)))
                .url().toString();
    }

    @Override
    public void close() {
        client.close();
        presigner.close();
    }
}

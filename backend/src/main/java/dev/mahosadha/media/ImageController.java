package dev.mahosadha.media;

import dev.mahosadha.identity.IdentityService;
import dev.mahosadha.issues.IssueService;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Configuration
class StorageConfig {
    @Bean
    S3Client s3(@Value("${app.storage.endpoint}") String endpoint,
        @Value("${app.storage.region}") String region,
        @Value("${app.storage.access-key}") String access,
        @Value("${app.storage.secret-key}") String secret) {
        return S3Client.builder().endpointOverride(URI.create(endpoint))
            .region(software.amazon.awssdk.regions.Region.of(region))
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(access,secret)))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build()).build();
    }
}

@RestController
@RequestMapping("/api/v1/issues/{issueId}/images")
public class ImageController {
    private final S3Client s3;
    private final JdbcClient db;
    private final IdentityService identity;
    private final IssueService issues;
    private final String bucket;
    public ImageController(S3Client s3,JdbcClient db,IdentityService identity,IssueService issues,
        @Value("${app.storage.bucket}") String bucket) {
        this.s3=s3;this.db=db;this.identity=identity;this.issues=issues;this.bucket=bucket;
    }
    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String,Object> upload(@PathVariable UUID issueId,@RequestPart("file") MultipartFile file,
        Authentication auth) throws java.io.IOException {
        issues.writable(issueId,auth);issues.active(issueId);
        byte[] bytes=file.getBytes();
        if (bytes.length==0 || bytes.length>5_000_000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Image must be at most 5 MB");
        try (ImageInputStream stream=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers=ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported image");
            var reader=readers.next();
            try {
                reader.setInput(stream);
                if (reader.getWidth(0)>6000 || reader.getHeight(0)>6000)
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Image dimensions exceed 6000 pixels");
                if (reader.read(0)==null)
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid image");
            } finally { reader.dispose(); }
        }
        String mime;
        if (bytes.length>=8 && bytes[0]==(byte)137 && bytes[1]==80 && bytes[2]==78 && bytes[3]==71) mime="image/png";
        else if (bytes.length>=3 && bytes[0]==(byte)255 && bytes[1]==(byte)216 && bytes[2]==(byte)255) mime="image/jpeg";
        else throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Only PNG and JPEG images are supported");
        UUID id=UUID.randomUUID();
        String key=issueId+"/"+id;
        s3.putObject(PutObjectRequest.builder().bucket(bucket).key(key).contentType(mime).build(),
            RequestBody.fromBytes(bytes));
        try {
            db.sql("INSERT INTO issue_images(id,issue_id,uploader_id,storage_key,mime_type,byte_size) VALUES (:id,:knowledge,:user,:key,:mime,:size)")
                .param("id",id).param("knowledge",issueId).param("user",identity.userId(auth))
                .param("key",key).param("mime",mime).param("size",bytes.length).update();
        } catch (RuntimeException ex) {
            try { s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build()); }
            catch (RuntimeException cleanup) { ex.addSuppressed(cleanup); }
            throw ex;
        }
        return Map.of("id",id,"url","/api/v1/issues/"+issueId+"/images/"+id);
    }
    @GetMapping("/{imageId}")
    public ResponseEntity<byte[]> image(@PathVariable UUID issueId,@PathVariable UUID imageId) {
        issues.get(issueId);
        var data=db.sql("SELECT storage_key,mime_type FROM issue_images WHERE id=:id AND issue_id=:knowledge")
            .param("id",imageId).param("knowledge",issueId).query((rs,n)->Map.of("key",rs.getString(1),"mime",rs.getString(2)))
            .optional().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Image not found"));
        var bytes=s3.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(data.get("key")).build()).asByteArray();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(data.get("mime")))
            .header("X-Content-Type-Options","nosniff")
            .cacheControl(CacheControl.noStore()).body(bytes);
    }
}

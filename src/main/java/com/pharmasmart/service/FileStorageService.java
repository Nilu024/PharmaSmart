package com.pharmasmart.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.UUID;

import com.pharmasmart.exception.BusinessRuleException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Stores prescription documents outside the web root under random names. The type is decided from the
 * file's first bytes (PDF, PNG or JPEG), never from the client-supplied name or content type.
 */
@Service
public class FileStorageService {
    public record Stored(String relativePath, String contentType, long size, String sha256) { }

    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private final Path root;
    private final Clock clock;

    public FileStorageService(@Value("${pharmasmart.upload-dir:./uploads}") String dir, Clock businessClock) {
        this.root = Paths.get(dir).toAbsolutePath().normalize();
        this.clock = businessClock;
    }

    public Stored store(MultipartFile file) {
        if (file == null || file.isEmpty()) { throw new BusinessRuleException("The file is empty."); }
        if (file.getSize() > MAX_BYTES) { throw new BusinessRuleException("The file is larger than 5 MB."); }
        try (InputStream in = file.getInputStream()) {
            byte[] bytes = in.readNBytes((int) MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) { throw new BusinessRuleException("The file is larger than 5 MB."); }
            String[] type = detect(bytes);
            LocalDate d = LocalDate.now(clock);
            Path dir = root.resolve(d.getYear() + "/" + String.format("%02d", d.getMonthValue()));
            Files.createDirectories(dir);
            String name = UUID.randomUUID() + type[1];
            Files.write(dir.resolve(name), bytes);
            String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            return new Stored(root.relativize(dir.resolve(name)).toString().replace('\\', '/'), type[0], bytes.length, sha);
        } catch (IOException | java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("Could not store the file", e);
        }
    }

    /** Resolves a stored path, refusing anything that escapes the upload directory. */
    public Resource load(String relativePath) {
        Path p = root.resolve(relativePath).normalize();
        if (!p.startsWith(root) || !Files.isRegularFile(p)) { throw new BusinessRuleException("Document not found."); }
        return new FileSystemResource(p);
    }

    private static String[] detect(byte[] b) {
        if (b.length > 4 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F') { return new String[]{"application/pdf", ".pdf"}; }
        if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') { return new String[]{"image/png", ".png"}; }
        if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) { return new String[]{"image/jpeg", ".jpg"}; }
        throw new BusinessRuleException("Only PDF, PNG or JPEG files are accepted.");
    }
}

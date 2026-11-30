package com.kanso.service;

import com.kanso.config.KansoProperties;
import com.kanso.web.ApiException;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
public class StorageService {

    private final Path root;

    public StorageService(KansoProperties properties) {
        this.root = Path.of(properties.storage().dir()).toAbsolutePath().normalize();
    }

    /** Stores the file under a per-Jira folder and returns its path relative to the storage root. */
    public String store(MultipartFile file, String jiraKey) {
        String original = file.getOriginalFilename() == null ? "file" : Path.of(file.getOriginalFilename()).getFileName().toString();
        String safeName = original.replaceAll("[^A-Za-z0-9._-]", "_");
        Path dir = root.resolve(jiraKey.replaceAll("[^A-Za-z0-9._-]", "_")).normalize();
        Path target = dir.resolve(UUID.randomUUID() + "-" + safeName).normalize();
        if (!target.startsWith(root)) {
            throw ApiException.badRequest("Invalid file name");
        }
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(dir);
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new ApiException(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR, "Could not store the file");
        }
        return root.relativize(target).toString();
    }

    public Resource load(String relativePath) {
        Path path = root.resolve(relativePath).normalize();
        if (!path.startsWith(root) || !Files.isRegularFile(path)) {
            throw ApiException.notFound("File");
        }
        return new FileSystemResource(path);
    }
}

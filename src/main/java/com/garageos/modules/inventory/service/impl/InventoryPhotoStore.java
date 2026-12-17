package com.garageos.modules.inventory.service.impl;

import com.garageos.core.exception.BusinessException;
import com.garageos.modules.media.storage.R2MediaStorageProvider;
import com.garageos.modules.media.util.EvidenceImageOps;
import com.garageos.modules.navigation.storage.MediaStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Inventory item photos, stored exactly like garage logos: in the private R2 bucket when it is configured (keys under
 * {@link #R2_PREFIX}), otherwise through the local-disk {@link MediaStorageService} (development, no R2 keys). Every
 * read goes through an authenticated endpoint; there is never a public link.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryPhotoStore {

    static final long MAX_PHOTO_BYTES = 8L * 1024 * 1024;

    static final int MAX_PHOTO_DIMENSION = 8000;

    static final String R2_PREFIX = "GarageST/inventory-items/";

    private final MediaStorageService mediaStorageService;
    private final R2MediaStorageProvider r2;

    public record StoredPhoto(String photoKey, String thumbnailKey) {
    }

    /** Validates (magic bytes, size, dimensions), makes a ~320 px JPEG thumbnail and stores both. */
    public StoredPhoto store(Long garageId, Long itemId, MultipartFile file) {

        byte[] bytes = readAndValidate(file);
        String extension = sniffExtension(bytes);

        byte[] thumbnail;

        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            BufferedImage resized = EvidenceImageOps.resize(image, EvidenceImageOps.THUMBNAIL_MAX_DIMENSION);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            EvidenceImageOps.writeJpeg(resized, out);
            thumbnail = out.toByteArray();
        } catch (IOException | RuntimeException e) {
            throw new BusinessException("The photo could not be processed. Use a JPEG or PNG image.");
        }

        String contentType = ".png".equals(extension) ? "image/png" : "image/jpeg";
        long stamp = System.currentTimeMillis();

        if (r2.isAvailable()) {
            String base = R2_PREFIX + garageId + "/" + itemId + "/";
            String photoKey = base + "photo-" + stamp + extension;
            String thumbKey = base + "thumb-" + stamp + ".jpg";
            r2.uploadBytes(photoKey, bytes, contentType);
            r2.uploadBytes(thumbKey, thumbnail, "image/jpeg");
            return new StoredPhoto(photoKey, thumbKey);
        }

        String folder = "inventory-items/" + garageId;
        String photoKey = mediaStorageService.uploadBytes(bytes, folder, extension);
        String thumbKey = mediaStorageService.uploadBytes(thumbnail, folder, ".jpg");

        return new StoredPhoto(photoKey, thumbKey);
    }

    public byte[] read(String key) {
        return key.startsWith(R2_PREFIX) ? r2.downloadBytes(key) : mediaStorageService.readBytes(key);
    }

    /** Best-effort: an orphaned old photo object is harmless. */
    public void delete(String key) {

        if (key == null) {
            return;
        }

        try {
            if (key.startsWith(R2_PREFIX)) {
                if (r2.isAvailable()) {
                    r2.deleteKey(key);
                }
            } else {
                mediaStorageService.delete(key);
            }
        } catch (RuntimeException e) {
            log.warn("[INVENTORY] Could not delete previous item photo.");
        }
    }

    static byte[] readAndValidate(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new BusinessException("Choose a photo to upload.");
        }

        if (file.getSize() > MAX_PHOTO_BYTES) {
            throw new BusinessException("The photo must be 8 MB or smaller.");
        }

        byte[] bytes;

        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException("The photo could not be read.");
        }

        if (bytes.length > MAX_PHOTO_BYTES) {
            throw new BusinessException("The photo must be 8 MB or smaller.");
        }

        if (sniffExtension(bytes) == null) {
            throw new BusinessException("Only JPEG or PNG photos are allowed.");
        }

        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));

            if (image == null) {
                throw new BusinessException("The photo is not a valid image.");
            }

            if (image.getWidth() > MAX_PHOTO_DIMENSION || image.getHeight() > MAX_PHOTO_DIMENSION) {
                throw new BusinessException("The photo dimensions must not exceed 8000 px.");
            }
        } catch (IOException e) {
            throw new BusinessException("The photo is not a valid image.");
        }

        return bytes;
    }

    /** Real file type from magic bytes - never from the client-supplied name / content type. */
    static String sniffExtension(byte[] b) {

        if (b != null && b.length > 8
                && (b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return ".png";
        }

        if (b != null && b.length > 3
                && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }

        return null;
    }

    public static String contentTypeOf(byte[] bytes) {
        return ".png".equals(sniffExtension(bytes)) ? "image/png" : "image/jpeg";
    }
}

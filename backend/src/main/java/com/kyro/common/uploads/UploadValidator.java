package com.kyro.common.uploads;

import com.kyro.common.ApiException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * Validates uploads by size, extension AND magic bytes (never trust the client's content type).
 * Max 4 MB: Vercel's proxy rejects request bodies of ~4.5 MB, so larger uploads could never arrive.
 */
@Component
public class UploadValidator {

    public static final long MAX_DOCUMENT_BYTES = 4L * 1024 * 1024;
    public static final long MAX_IMAGE_BYTES = 2L * 1024 * 1024;

    public enum Kind { PDF, CSV, XLSX, IMAGE }

    public void requirePdf(MultipartFile f) { require(f, Kind.PDF); }
    public void requireCsv(MultipartFile f) { require(f, Kind.CSV); }
    public void requireXlsx(MultipartFile f) { require(f, Kind.XLSX); }

    /** Returns the detected image content type (image/png, image/jpeg, image/webp). */
    public String requireImage(MultipartFile f) {
        require(f, Kind.IMAGE);
        return detectImageType(head(f, 12));
    }

    public Kind detectSpreadsheetOrCsv(MultipartFile f) {
        String name = name(f);
        if (name.endsWith(".xlsx")) { require(f, Kind.XLSX); return Kind.XLSX; }
        if (name.endsWith(".csv")) { require(f, Kind.CSV); return Kind.CSV; }
        throw ApiException.badRequest("Please upload a .csv or .xlsx file.");
    }

    public void require(MultipartFile f, Kind kind) {
        if (f == null || f.isEmpty()) throw ApiException.badRequest("No file uploaded.");
        long max = kind == Kind.IMAGE ? MAX_IMAGE_BYTES : MAX_DOCUMENT_BYTES;
        if (f.getSize() > max) throw ApiException.badRequest("File is too large (max " + (max / (1024 * 1024)) + " MB).");
        String name = name(f);
        byte[] head = head(f, 512);
        switch (kind) {
            case PDF -> {
                if (!name.endsWith(".pdf") || !startsWith(head, "%PDF-".getBytes())) throw ApiException.badRequest("Please upload a valid .pdf file.");
            }
            case XLSX -> {
                if (!name.endsWith(".xlsx") || !startsWith(head, new byte[]{0x50, 0x4B, 0x03, 0x04})) throw ApiException.badRequest("Please upload a valid .xlsx file.");
            }
            case CSV -> {
                if (!(name.endsWith(".csv") || name.endsWith(".txt"))) throw ApiException.badRequest("Please upload a .csv file.");
                for (byte b : head) if (b == 0) throw ApiException.badRequest("That file does not look like a text CSV file.");
            }
            case IMAGE -> {
                if (detectImageType(head) == null) throw ApiException.badRequest("Please upload a PNG, JPEG or WebP image.");
            }
        }
    }

    static String detectImageType(byte[] h) {
        if (startsWith(h, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A})) return "image/png";
        if (startsWith(h, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) return "image/jpeg";
        if (h.length >= 12 && startsWith(h, "RIFF".getBytes()) && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') return "image/webp";
        return null;
    }

    private static String name(MultipartFile f) {
        return f.getOriginalFilename() == null ? "" : f.getOriginalFilename().toLowerCase(Locale.ROOT);
    }

    private static byte[] head(MultipartFile f, int n) {
        try (InputStream in = f.getInputStream()) {
            return in.readNBytes(n);
        } catch (IOException e) {
            throw ApiException.badRequest("Could not read the uploaded file.");
        }
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) if (data[i] != prefix[i]) return false;
        return true;
    }
}

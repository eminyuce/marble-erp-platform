package com.ozerler.marble.validation;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.ozerler.marble.config.ObjectStorageProperties;
import com.ozerler.marble.exception.FileValidationException;
import com.ozerler.marble.support.TestFiles;

class FileUploadValidatorTest {

    private FileUploadValidator validator;

    @BeforeEach
    void setUp() {
        ObjectStorageProperties properties = new ObjectStorageProperties();
        properties.setMaxFileSizeBytes(1024);
        validator = new FileUploadValidator(properties, new SvgContentValidator());
    }

    private static FileUploadValidator officeValidator() {
        ObjectStorageProperties properties = new ObjectStorageProperties();
        properties.setMaxFileSizeBytes(1024 * 1024);
        return new FileUploadValidator(properties, new SvgContentValidator());
    }

    @Test
    @DisplayName("valid PNG is accepted")
    void validPng() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", TestFiles.png());
        FileUploadValidator.ValidatedUpload result = validator.validate(file);
        Assertions.assertThat(result.cleanExtension()).isEqualTo("png");
        Assertions.assertThat(result.mimeType()).isEqualTo("image/png");
    }

    @Test
    @DisplayName("a raster image larger than the allowed edge is rejected")
    void oversizedRasterIsRejected() {
        byte[] png = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 'I', 'H', 'D', 'R',
                0x00, 0x00, 0x23, 0x28, 0x00, 0x00, 0x00, 0x01
        };
        MockMultipartFile file = new MockMultipartFile("file", "huge.png", "image/png", png);
        Assertions.assertThatThrownBy(() -> validator.validate(file))
                .isInstanceOf(FileValidationException.class)
                .hasMessageContaining("Görsel boyutu");
    }

    @Test
    @DisplayName("valid WebP is accepted")
    void validWebp() {
        MockMultipartFile file = new MockMultipartFile("file", "a.webp", "image/webp", TestFiles.webp());
        Assertions.assertThat(validator.validate(file).cleanExtension()).isEqualTo("webp");
    }

    @Test
    @DisplayName("oversized file is rejected")
    void oversizedFile() {
        byte[] big = new byte[2048];
        System.arraycopy(TestFiles.jpeg(), 0, big, 0, TestFiles.jpeg().length);
        MockMultipartFile file = new MockMultipartFile("file", "big.jpg", "image/jpeg", big);
        Assertions.assertThatThrownBy(() -> validator.validate(file))
                .isInstanceOf(FileValidationException.class)
                .hasMessageContaining("maximum");
    }

    @Test
    @DisplayName("empty file is rejected")
    void emptyFile() {
        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", new byte[0]);
        Assertions.assertThatThrownBy(() -> validator.validate(file))
                .isInstanceOf(FileValidationException.class);
    }

    @Test
    @DisplayName("valid Markdown file is accepted")
    void validMarkdown() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "jeoloji.md", "text/markdown", "# Ocak notu".getBytes());
        FileUploadValidator.ValidatedUpload result = validator.validate(file);
        Assertions.assertThat(result.cleanExtension()).isEqualTo("md");
        Assertions.assertThat(result.mimeType()).isEqualTo("text/markdown");
    }

    @Test
    @DisplayName("invalid extension is rejected")
    void invalidExtension() {
        MockMultipartFile file = new MockMultipartFile("file", "a.exe", "application/octet-stream", "MZ".getBytes());
        Assertions.assertThatThrownBy(() -> validator.validate(file))
                .isInstanceOf(FileValidationException.class);
    }

    @Test
    @DisplayName("client Content-Type is ignored when the bytes match the extension")
    void clientContentTypeIsIgnored() {
        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "application/pdf", TestFiles.jpeg());
        FileUploadValidator.ValidatedUpload result = validator.validate(file);
        Assertions.assertThat(result.mimeType()).isEqualTo("image/jpeg");
    }

    @Test
    @DisplayName("content whose detected type is outside the allowlist is rejected")
    void detectedTypeOutsideAllowlist() {
        MockMultipartFile file = new MockMultipartFile("file", "data.csv", "text/csv", TestFiles.png());
        Assertions.assertThatThrownBy(() -> validator.validate(file))
                .isInstanceOf(FileValidationException.class)
                .hasMessageContaining("content type");
    }

    @Test
    @DisplayName("Tika detects markdown and the stored type stays text/markdown")
    void markdownDetectionUsesTika() {
        byte[] content = "# Ocak notu".getBytes();
        Assertions.assertThat(FileUploadValidator.detectMimeType("jeoloji.md", content)).isEqualTo("text/markdown");

        MockMultipartFile file = new MockMultipartFile("file", "jeoloji.md", "application/octet-stream", content);
        Assertions.assertThat(validator.validate(file).mimeType()).isEqualTo("text/markdown");
    }

    @Test
    @DisplayName("plain text renamed to xls is rejected")
    void plainTextXlsIsRejected() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "notes.xls", "application/vnd.ms-excel", "fake-xls-content".getBytes());
        Assertions.assertThatThrownBy(() -> validator.validate(file))
                .isInstanceOf(FileValidationException.class)
                .hasMessageContaining("content type");
    }

    @Test
    @DisplayName("OLE compound document with an xls name is accepted")
    void oleXlsIsAccepted() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "sheet.xls", "application/octet-stream", TestFiles.oleCompound());
        Assertions.assertThat(validator.validate(file).mimeType()).isEqualTo("application/vnd.ms-excel");
    }

    @Test
    @DisplayName("valid DOCX package is accepted")
    void validDocx() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "analysis.docx", "application/octet-stream", TestFiles.docx());
        FileUploadValidator.ValidatedUpload result = officeValidator().validate(file);
        Assertions.assertThat(result.cleanExtension()).isEqualTo("docx");
        Assertions.assertThat(result.mimeType()).isEqualTo(
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    }

    @Test
    @DisplayName("valid XLSX package is accepted")
    void validXlsx() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "density.xlsx", "application/octet-stream", TestFiles.xlsx());
        FileUploadValidator.ValidatedUpload result = officeValidator().validate(file);
        Assertions.assertThat(result.cleanExtension()).isEqualTo("xlsx");
        Assertions.assertThat(result.mimeType()).isEqualTo(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    }

    @Test
    @DisplayName("plain ZIP renamed to DOCX is rejected")
    void plainZipRenamedToDocx() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "notes.docx", "application/zip", TestFiles.plainZip());
        Assertions.assertThatThrownBy(() -> officeValidator().validate(file))
                .isInstanceOf(FileValidationException.class)
                .hasMessageContaining("Office Open XML");
    }

    @Test
    @DisplayName("plain ZIP renamed to XLSX is rejected")
    void plainZipRenamedToXlsx() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "notes.xlsx", "application/zip", TestFiles.plainZip());
        Assertions.assertThatThrownBy(() -> officeValidator().validate(file))
                .isInstanceOf(FileValidationException.class)
                .hasMessageContaining("Office Open XML");
    }

    @Test
    @DisplayName("truncated ZIP renamed to an Office extension is rejected")
    void truncatedZipRenamedToOfficeExtension() {
        MockMultipartFile docx = new MockMultipartFile(
                "file", "broken.docx", "application/zip", TestFiles.zipOffice());
        MockMultipartFile xlsx = new MockMultipartFile(
                "file", "broken.xlsx", "application/zip", TestFiles.zipOffice());
        Assertions.assertThatThrownBy(() -> validator.validate(docx))
                .isInstanceOf(FileValidationException.class)
                .hasMessageContaining("Office Open XML");
        Assertions.assertThatThrownBy(() -> validator.validate(xlsx))
                .isInstanceOf(FileValidationException.class)
                .hasMessageContaining("Office Open XML");
    }

    @Test
    @DisplayName("malicious filename with path traversal is rejected")
    void maliciousFilename() {
        MockMultipartFile file = new MockMultipartFile("file", "..\\evil.jpg", "image/jpeg", TestFiles.jpeg());
        Assertions.assertThatThrownBy(() -> validator.validate(file))
                .isInstanceOf(FileValidationException.class);
    }
}

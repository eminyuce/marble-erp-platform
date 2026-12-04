package com.ozerler.marble.controller;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.ozerler.marble.common.Constants;
import com.ozerler.marble.dto.FileStorageDto;
import com.ozerler.marble.dto.PresignedDownload;
import com.ozerler.marble.exception.FileAccessDeniedException;
import com.ozerler.marble.exception.FileValidationException;
import com.ozerler.marble.exception.StoredFileNotFoundException;
import com.ozerler.marble.model.response.BackEndResponse;
import com.ozerler.marble.model.response.ServiceStatus;
import com.ozerler.marble.model.response.Status;
import com.ozerler.marble.service.FileStorageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/upload")
@RequiredArgsConstructor
public class FileUploadController extends AbstractController {

    private final FileStorageService fileStorageService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public @ResponseBody BackEndResponse uploadFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "entityType", required = false, defaultValue = "BLOCK") String entityType,
            @RequestParam(value = "entityId", required = false) Long entityId) {

        BackEndResponse ber = new BackEndResponse();
        ServiceStatus serviceStatus = new ServiceStatus();
        Status status = new Status();
        status.setErrorCode(Constants.NO_ERR);

        try {
            log.info(
                    "Uploading file {} for entityType={} entityId={}",
                    file.getOriginalFilename(),
                    entityType,
                    entityId);
            FileStorageDto dto = fileStorageService.storeFileView(file, entityType, entityId);

            HttpHeaders responseHeaders = new HttpHeaders();
            ResponseEntity<FileStorageDto> resp = new ResponseEntity<>(dto, responseHeaders, HttpStatus.OK);

            ber.setResponse(resp);
            serviceStatus.setHttpStatus(HttpStatus.OK);
            status.setMessage("File upload successful");
            serviceStatus.setStatus(status);
            ber.setServiceStatus(serviceStatus);
        } catch (FileValidationException e) {
            log.warn("File upload rejected for {}: {}", file.getOriginalFilename(), e.getMessage());
            ber = buildFatalResponse(ber, serviceStatus, status, e.getMessage(), Constants.ERR_BAD_REQUEST);
            serviceStatus.setHttpStatus(HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            log.error("File upload failed for {}", file.getOriginalFilename(), e);
            ber = buildFatalResponse(ber, serviceStatus, status, "uploadFile: " + e.getMessage(), Constants.ERR_FATAL);
        }

        return ber;
    }

    @PostMapping(value = "/multiple", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public @ResponseBody BackEndResponse uploadMultipleFiles(
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(value = "entityType", required = false, defaultValue = "BLOCK") String entityType,
            @RequestParam(value = "entityId", required = false) Long entityId) {

        BackEndResponse ber = new BackEndResponse();
        ServiceStatus serviceStatus = new ServiceStatus();
        Status status = new Status();
        status.setErrorCode(Constants.NO_ERR);

        try {
            log.info("Uploading {} files for entityType={} entityId={}", files.size(), entityType, entityId);
            List<FileStorageDto> uploadedList = new ArrayList<>();
            for (MultipartFile file : files) {
                if (!file.isEmpty()) {
                    uploadedList.add(fileStorageService.storeFileView(file, entityType, entityId));
                }
            }

            HttpHeaders responseHeaders = new HttpHeaders();
            ResponseEntity<List<FileStorageDto>> resp =
                    new ResponseEntity<>(uploadedList, responseHeaders, HttpStatus.OK);

            ber.setResponse(resp);
            serviceStatus.setHttpStatus(HttpStatus.OK);
            status.setMessage("Multi-file upload successful");
            serviceStatus.setStatus(status);
            ber.setServiceStatus(serviceStatus);
        } catch (FileValidationException e) {
            log.warn("Multi-file upload rejected: {}", e.getMessage());
            ber = buildFatalResponse(ber, serviceStatus, status, e.getMessage(), Constants.ERR_BAD_REQUEST);
            serviceStatus.setHttpStatus(HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            log.error("Multi-file upload failed", e);
            ber =
                    buildFatalResponse(
                            ber,
                            serviceStatus,
                            status,
                            "uploadMultipleFiles: " + e.getMessage(),
                            Constants.ERR_FATAL);
        }

        return ber;
    }

    @DeleteMapping("/{id}")
    public @ResponseBody BackEndResponse deleteFileById(@PathVariable("id") Long id) {
        BackEndResponse ber = new BackEndResponse();
        ServiceStatus serviceStatus = new ServiceStatus();
        Status status = new Status();
        status.setErrorCode(Constants.NO_ERR);

        try {
            log.info("Deleting file storage record with id {}", id);
            boolean deleted = fileStorageService.deleteFileRecord(id);
            if (deleted) {
                ResponseEntity<Void> resp = ResponseEntity.ok().build();
                ber.setResponse(resp);
                serviceStatus.setHttpStatus(HttpStatus.OK);
                status.setMessage("File deleted successfully");
                serviceStatus.setStatus(status);
                ber.setServiceStatus(serviceStatus);
            } else {
                serviceStatus.setHttpStatus(HttpStatus.NOT_FOUND);
                status.setErrorCode(Constants.ERR_NOT_FOUND);
                status.setMessage("File not found to delete");
                status.addError("Not found");
                serviceStatus.setStatus(status);
                ber.setServiceStatus(serviceStatus);
            }
        } catch (Exception e) {
            log.error("A serious error occurred in deleteFileById {}", id, e);
            ber = buildFatalResponse(ber, serviceStatus, status, "deleteFileById", Constants.ERR_FATAL);
        }

        return ber;
    }

    @DeleteMapping
    public @ResponseBody BackEndResponse revertUpload(@RequestBody String filePayload) {
        BackEndResponse ber = new BackEndResponse();
        ServiceStatus serviceStatus = new ServiceStatus();
        Status status = new Status();
        status.setErrorCode(Constants.NO_ERR);

        try {
            String payload;
            if (filePayload != null) {
                payload = filePayload.trim();
            } else {
                payload = "";
            }
            log.info("Reverting file upload with payload {}", payload);
            boolean deleted = false;

            // Check if payload is numeric ID
            if (payload.matches("^\\d+$")) {
                deleted = fileStorageService.deleteFileRecord(Long.parseLong(payload));
            } else {
                deleted = fileStorageService.deleteFile(payload);
            }

            if (deleted) {
                ResponseEntity<Void> resp = ResponseEntity.ok().build();
                ber.setResponse(resp);
                serviceStatus.setHttpStatus(HttpStatus.OK);
                status.setMessage("File deleted successfully");
                serviceStatus.setStatus(status);
                ber.setServiceStatus(serviceStatus);
            } else {
                serviceStatus.setHttpStatus(HttpStatus.NOT_FOUND);
                status.setErrorCode(Constants.ERR_NOT_FOUND);
                status.setMessage("File not found to revert");
                status.addError("Not found");
                serviceStatus.setStatus(status);
                ber.setServiceStatus(serviceStatus);
            }
        } catch (Exception e) {
            log.error("A serious error occurred in revertUpload", e);
            ber = buildFatalResponse(ber, serviceStatus, status, "revertUpload", Constants.ERR_FATAL);
        }

        return ber;
    }

    @GetMapping("/{id}/download-url")
    public @ResponseBody BackEndResponse createDownloadUrl(@PathVariable("id") Long id) {
        BackEndResponse ber = new BackEndResponse();
        ServiceStatus serviceStatus = new ServiceStatus();
        Status status = new Status();
        status.setErrorCode(Constants.NO_ERR);

        try {
            PresignedDownload download = fileStorageService.createPresignedDownload(id);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("url", download.url());
            payload.put("expiresInSeconds", download.expiresInSeconds());
            payload.put("expiresAt", download.expiresAt().toString());

            HttpHeaders responseHeaders = new HttpHeaders();
            ResponseEntity<Map<String, Object>> resp = new ResponseEntity<>(payload, responseHeaders, HttpStatus.OK);

            ber.setResponse(resp);
            serviceStatus.setHttpStatus(HttpStatus.OK);
            status.setMessage("Download URL created");
            serviceStatus.setStatus(status);
            ber.setServiceStatus(serviceStatus);
        } catch (FileAccessDeniedException denied) {
            throw denied;
        } catch (StoredFileNotFoundException e) {
            serviceStatus.setHttpStatus(HttpStatus.NOT_FOUND);
            status.setErrorCode(Constants.ERR_NOT_FOUND);
            status.setMessage(e.getMessage());
            status.addError("Not found");
            serviceStatus.setStatus(status);
            ber.setServiceStatus(serviceStatus);
        } catch (Exception e) {
            log.error("Failed to create download URL for fileId={}", id, e);
            ber = buildFatalResponse(ber, serviceStatus, status, "createDownloadUrl", Constants.ERR_FATAL);
        }

        return ber;
    }

    @GetMapping("/view/{id}")
    public ResponseEntity<Resource> viewFile(@PathVariable("id") Long id, HttpServletRequest request) {
        return serveFile(id, false, request);
    }

    @GetMapping("/download/{id}")
    public ResponseEntity<Resource> downloadFile(@PathVariable("id") Long id, HttpServletRequest request) {
        return serveFile(id, true, request);
    }

    private ResponseEntity<Resource> serveFile(Long id, boolean attachment, HttpServletRequest request) {
        Optional<URI> redirect = fileStorageService.browserLocation(id, request.getServerName(), attachment);
        if (redirect.isPresent()) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(redirect.get())
                    .cacheControl(CacheControl.noStore())
                    .build();
        }
        FileStorageDto fileStorage = fileStorageService.requireAccessibleFileView(id);
        Resource resource = fileStorageService.loadAsResource(id);

        String originalName = fileStorage.getOriginalName();
        if (originalName == null || originalName.isBlank()) {
            originalName = fileStorage.getFileName();
        }

        String mime = fileStorage.getMimeType();
        if (mime == null || mime.isBlank()) {
            mime = "application/octet-stream";
        }
        if (!attachment && fileStorage.isMarkdown()) {
            mime = "text/plain;charset=UTF-8";
        }

        ContentDisposition.Builder value;
        if (attachment) {
            value = ContentDisposition.attachment();
        } else {
            value = ContentDisposition.inline();
        }
        ContentDisposition contentDisposition = value
                .filename(originalName, StandardCharsets.UTF_8)
                .build();

        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(mime))
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                .header("X-Content-Type-Options", "nosniff");

        if (mime.toLowerCase().contains("svg")) {
            builder.header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox");
        }
        if (fileStorage.getFileSize() != null && fileStorage.getFileSize() > 0) {
            builder.contentLength(fileStorage.getFileSize());
        }
        return builder.body(resource);
    }
}

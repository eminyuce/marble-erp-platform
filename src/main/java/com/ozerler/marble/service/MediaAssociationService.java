package com.ozerler.marble.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.exception.MediaException;
import com.ozerler.marble.media.MediaAccess;
import com.ozerler.marble.media.MediaStatus;
import com.ozerler.marble.media.MediaUrls;
import com.ozerler.marble.model.MediaAsset;
import com.ozerler.marble.model.MediaAssociation;
import com.ozerler.marble.repository.MediaAssetRepository;
import com.ozerler.marble.repository.MediaAssociationRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Keeps document HTML and media_association rows aligned.
 * Removing an image from one document marks it UNUSED only when no document still uses it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaAssociationService extends AbstractService {

    private final MediaAssetRepository mediaAssetRepository;
    private final MediaAssociationRepository mediaAssociationRepository;
    private final MediaAccess mediaAccess;

    @Transactional
    public void sync(String entityType, Long entityId, String associationType, String html) {
        if (entityType == null || entityId == null || associationType == null) {
            return;
        }
        Set<Long> referenced = mediaIds(html);
        List<MediaAssociation> current = mediaAssociationRepository
                .findByEntityTypeAndEntityIdAndAssociationType(entityType, entityId, associationType);
        Set<Long> previous = new HashSet<>();
        for (MediaAssociation association : current) {
            previous.add(association.getMediaAsset().getId());
        }
        for (Long mediaId : referenced) {
            if (!previous.contains(mediaId)) {
                link(entityType, entityId, associationType, mediaId);
            } else {
                restore(mediaId);
            }
        }
        for (MediaAssociation association : current) {
            Long mediaId = association.getMediaAsset().getId();
            if (!referenced.contains(mediaId)) {
                mediaAssociationRepository.delete(association);
                releaseIfUnused(mediaId);
            }
        }
        log.info("Media associations synced entityType={} entityId={} referenced={}",
                entityType, entityId, referenced.size());
    }

    static Set<Long> mediaIds(String html) {
        Set<Long> ids = new HashSet<>();
        if (html == null || html.isBlank()) {
            return ids;
        }
        Document document = Jsoup.parse(html);
        for (Element image : document.select("img[src]")) {
            Long id = MediaUrls.idFrom(image.attr("src"));
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private void link(String entityType, Long entityId, String associationType, Long mediaId) {
        MediaAsset asset = mediaAssetRepository.findById(mediaId)
                .orElseThrow(() -> new MediaException(
                        HttpStatus.BAD_REQUEST, "An image in the document was not found"));
        if (asset.getStatus() == MediaStatus.DELETED || asset.getStatus() == MediaStatus.FAILED) {
            throw new MediaException(HttpStatus.BAD_REQUEST, "An image in the document is not available");
        }
        if (!mediaAccess.canAssociate(asset)) {
            throw new MediaException(HttpStatus.FORBIDDEN, "You cannot use another person's file");
        }
        MediaAssociation association = new MediaAssociation();
        association.setMediaAsset(asset);
        association.setEntityType(entityType);
        association.setEntityId(entityId);
        association.setAssociationType(associationType);
        mediaAssociationRepository.save(association);
        if (asset.getStatus() == MediaStatus.UNUSED) {
            asset.setStatus(MediaStatus.ACTIVE);
            mediaAssetRepository.save(asset);
        }
    }

    private void restore(Long mediaId) {
        mediaAssetRepository.findById(mediaId).ifPresent(asset -> {
            if (asset.getStatus() == MediaStatus.UNUSED) {
                asset.setStatus(MediaStatus.ACTIVE);
                mediaAssetRepository.save(asset);
            }
        });
    }

    private void releaseIfUnused(Long mediaId) {
        if (mediaAssociationRepository.countByMediaAssetId(mediaId) > 0) {
            return;
        }
        mediaAssetRepository.findById(mediaId).ifPresent(asset -> {
            if (asset.getStatus() == MediaStatus.ACTIVE) {
                asset.setStatus(MediaStatus.UNUSED);
                mediaAssetRepository.save(asset);
            }
        });
    }
}

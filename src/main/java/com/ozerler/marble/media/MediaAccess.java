package com.ozerler.marble.media;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.ozerler.marble.exception.MediaException;
import com.ozerler.marble.model.MediaAsset;

/**
 * Owner and administrator checks for media records.
 */
@Component
public class MediaAccess {

    public String currentUserId() {
        Authentication authentication = authentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new MediaException(HttpStatus.UNAUTHORIZED, "Authentication is required");
        }
        String name = authentication.getName();
        if (name == null || name.isBlank() || "anonymousUser".equals(name)) {
            throw new MediaException(HttpStatus.UNAUTHORIZED, "Authentication is required");
        }
        return name;
    }

    public boolean isAdmin() {
        Authentication authentication = authentication();
        if (authentication == null) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if ("ROLE_ADMIN".equals(authority.getAuthority()) || "ROLE_EXECUTIVE".equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    public boolean owns(MediaAsset asset) {
        return asset.getOwnerId() != null && asset.getOwnerId().equals(currentUserId());
    }

    public boolean canAssociate(MediaAsset asset) {
        return isAdmin() || owns(asset);
    }

    private static Authentication authentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
}

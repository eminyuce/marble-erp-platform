-- Editor and library media. Binaries stay in the existing RustFS bucket.
-- file_storage remains the attachment table. This table is the lifecycle record
-- for images referenced from HTML by a stable application URL.

CREATE TABLE media_asset
(
    id                BIGSERIAL PRIMARY KEY,
    object_key        VARCHAR(500)  NOT NULL,
    bucket_name       VARCHAR(100)  NOT NULL,
    original_filename VARCHAR(255)  NOT NULL,
    stored_filename   VARCHAR(255)  NOT NULL,
    content_type      VARCHAR(100)  NOT NULL,
    file_extension    VARCHAR(16)   NOT NULL,
    file_size         BIGINT        NOT NULL,
    media_category    VARCHAR(32)   NOT NULL,
    storage_provider  VARCHAR(32)   NOT NULL DEFAULT 'rustfs',
    checksum          VARCHAR(64),
    owner_id          VARCHAR(128)  NOT NULL,
    status            VARCHAR(32)   NOT NULL,
    deleted_at        TIMESTAMP,
    created_date      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_date      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    add_user_id       VARCHAR(128),
    update_user_id    VARCHAR(128),
    CONSTRAINT uq_media_asset_bucket_key UNIQUE (bucket_name, object_key)
);

CREATE INDEX idx_media_asset_owner ON media_asset (owner_id);
CREATE INDEX idx_media_asset_status_updated ON media_asset (status, updated_date);
CREATE INDEX idx_media_asset_deleted_at ON media_asset (deleted_at);

-- entity_type + entity_id follow file_storage. A foreign key to every ERP table
-- is not possible, so integrity is enforced in the media service.
CREATE TABLE media_association
(
    id               BIGSERIAL PRIMARY KEY,
    media_asset_id   BIGINT       NOT NULL REFERENCES media_asset (id),
    entity_type      VARCHAR(50)  NOT NULL,
    entity_id        BIGINT       NOT NULL,
    association_type VARCHAR(50)  NOT NULL,
    created_date     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_media_association UNIQUE (media_asset_id, entity_type, entity_id, association_type)
);

CREATE INDEX idx_media_association_entity ON media_association (entity_type, entity_id);
CREATE INDEX idx_media_association_asset ON media_association (media_asset_id);

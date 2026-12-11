# Media library

TinyMCE images and other library files are stored in the existing RustFS bucket. PostgreSQL stores metadata and document links. HTML stores a stable application path.

The attachment flow (`/api/upload` and `file_storage`) is unchanged. This module does not open a second S3 client and does not create a second bucket.

## Architecture

```mermaid
flowchart LR
    editor[TinyMCE]
    api[MediaController]
    upload[MediaUploadService]
    deliver[MediaDeliveryService]
    assoc[MediaAssociationService]
    storage[ObjectStorageService]
    rustfs[RustFS bucket erp-files]
    db[(media_asset and media_association)]

    editor -->|POST multipart| api
    api --> upload
    api --> deliver
    upload --> storage
    deliver --> storage
    storage --> rustfs
    upload --> db
    deliver --> db
    assoc --> db
```

```mermaid
sequenceDiagram
    participant Browser
    participant App
    participant DB
    participant RustFS
    Browser->>App: POST /api/v1/media/tinymce/upload
    App->>App: Detect type and decode image
    App->>DB: status UPLOADING
    App->>RustFS: stream object
    App->>DB: status ACTIVE and checksum
    App-->>Browser: location /api/v1/media/{id}/content
    Browser->>App: save notes HTML
    App->>DB: media_association rows
    Browser->>App: GET /api/v1/media/{id}/content
    App->>RustFS: stream download
    App-->>Browser: image bytes
```

## Configuration

Values live under `app.media.library` in `application.yml`. Secrets stay in the existing RustFS settings (`RUSTFS_ENDPOINT`, `RUSTFS_ACCESS_KEY`, `RUSTFS_SECRET_KEY`, `RUSTFS_BUCKET`). Do not add a second credential set.

| Variable | Meaning | Default |
| :--- | :--- | :--- |
| `MEDIA_MAX_FILE_SIZE` | Largest accepted library file | `10MB` |
| `MEDIA_UNUSED_RETENTION` | How long an unused object is kept | `PT24H` |
| `MEDIA_CLEANUP_CRON` | When cleanup runs | `0 30 3 * * ?` |
| `MEDIA_CLEANUP_DRY_RUN` | Log eligible rows and skip deletion | `false` |
| `MEDIA_MAX_PIXELS` | Decoded pixel cap | `10000000` |

Local profile uses `app.storage.type=memory`, so uploads do not need a running RustFS process.

## Object keys

Keys are generated on the server. The original file name is stored only as metadata.

```text
images/tinymce/{year}/{month}/{uuid}.png
images/products/{year}/{month}/{uuid}.jpg
documents/attachments/{year}/{month}/{uuid}.pdf
```

Year and month are the UTC date of the upload. The bucket remains `erp-files`.

## Database

`V41__media_assets.sql` adds:

- `media_asset` — metadata, owner, checksum, and status
- `media_association` — which ERP record uses the asset

`entity_type` and `entity_id` match `file_storage`. One foreign key cannot point at every business table, so the service checks the asset before it creates a link.

Statuses: `UPLOADING`, `ACTIVE`, `UNUSED`, `PENDING_DELETION`, `DELETED`, `FAILED`.

## API

All routes require an authenticated session. Uploads also send the CSRF header.

| Method | Path | Result |
| :--- | :--- | :--- |
| POST | `/api/v1/media/tinymce/upload` | `{ "location": "/api/v1/media/{id}/content" }` |
| POST | `/api/v1/media/upload` | Metadata. Optional `category`. |
| GET | `/api/v1/media` | The caller's files. Administrators see every non-deleted file. |
| GET | `/api/v1/media/{id}` | Metadata |
| GET | `/api/v1/media/{id}/content` | Streamed bytes, with `ETag` |
| DELETE | `/api/v1/media/{id}` | Marks the file for deletion when nothing references it |

The content response does not redirect to RustFS. Image HTML keeps working if the RustFS address changes.

An authenticated user can read an `ACTIVE` file that is linked to a document, or any file they own. Other people's unlinked files are rejected.

## TinyMCE

`editor-setup.js` uploads images, pasted images, and dropped images before the form is saved. If a `data:` or `blob:` URL is still in the HTML, the save stops.

Block notes, block sale notes, and project notes call `MediaAssociationService.sync` after a successful save. Other note fields can call the same method with their entity type and association type.

## Lifecycle

1. Upload writes the object and marks the row `ACTIVE`.
2. Saving a document links the image ids found in the HTML.
3. An image removed from every document becomes `UNUSED`.
4. Cleanup deletes `UNUSED`, `PENDING_DELETION`, `FAILED`, and stuck `UPLOADING` rows only after the retention window and only when the association count is zero.
5. A RustFS delete error leaves the row so the next run can retry.
6. `MEDIA_CLEANUP_DRY_RUN=true` lists candidates and does not delete them.

If the object upload succeeds and the following database update fails, the row stays `UPLOADING`. Cleanup removes that object after the retention window. If the database insert fails before the upload, nothing is written to RustFS.

## Troubleshooting

- **415 or 400 on upload:** the bytes are not JPEG, PNG, WebP, GIF, or, for the general endpoint, PDF. SVG is rejected. The browser's Content-Type is ignored.
- **403 on an image:** the file is not yours and it is not linked to a document.
- **409 on delete:** a document still references the file.
- **Image missing after save:** the form was saved before `uploadImages()` finished, or the HTML still contains a data URL. The editor blocks that save.

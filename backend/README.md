# OpenDrive backend

[Project overview](../README.md) · [Frontend guide](../frontend/README.md)

The Spring Boot API manages file ownership, directory structure, quota checks and recovery. MongoDB holds the metadata. Cloudinary holds the assets. A rename or folder move changes database records without uploading the file again.

**Java 21 · Spring Boot · Spring Security · Spring Data MongoDB · Google OAuth · JWT**

## Local setup

Use JDK 21 and a MongoDB replica set or Atlas cluster. The project includes the Maven wrapper. From the repository root, run the following commands.

```sh
cd backend
chmod +x mvnw
./mvnw test
cp .env.example .env
```

Keep an existing local `.env` if you already have one. Compare it with the [template](.env.example). Spring imports the file as Java properties relative to the working directory. Use **unquoted values** and run the server from `backend/`.

| Variable | Purpose |
| --- | --- |
| `FRONTEND_URI` | Browser origin, locally `http://localhost:5173` |
| `APP_ENVIRONMENT` | Use `local` for local HTTP and `production` for HTTPS deployment |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Google OAuth web client credentials |
| `GOOGLE_REDIRECT_URI` | Exact registered redirect, locally `http://localhost:5173` |
| `MONGODB_URI`, `MONGODB_DATABASE` | MongoDB connection string and database name. The default database is `Drive`. |
| `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | Cloudinary account used for uploads and deletions |
| `JWT_SECRET` | Private signing key. Generate a fresh value with `openssl rand -hex 32`. |
| `DRIVE_MOVE_TRANSACTIONS` | Defaults to `true` for moves involving descendants |
| `DRIVE_CLEANUP_ENABLED` | Defaults to `false`. See [Trash retention](#trash-retention) before enabling. |

Register `http://localhost:5173` as the local Google OAuth web origin and redirect. The frontend uses the same client ID and redirect. Keep secrets out of Git and use a disposable database and cloud account for deletion tests.

```sh
./mvnw spring-boot:run
```

In another terminal, verify the public health endpoint and an authenticated route.

```sh
curl -i http://localhost:8080/drive/ok
curl -i http://localhost:8080/drive
```

Expect `200 OK` with body `ok` from the first request and `401` from the second without a session. The health endpoint checks HTTP responsiveness only.

## Request lifecycle

The frontend sends a Google authorization code to the backend. After verifying the identity, the server issues a JWT in an HTTP-only cookie. Spring Security resolves the signed-in user for Drive requests. Reads and writes use that account ID to scope database operations.

### API reference

Paths and query parameter names are case-sensitive. Uploads use multipart form data. The examples below use `{kind}` for `file` or `folder`. For those routes, supply the matching `fileId` or `folderId`.

| Method | Path | Input or behavior |
| --- | --- | --- |
| POST | `/google/signin` | Google authorization `code` |
| GET | `/google/session` | Current user |
| POST | `/google/logout` | Clear the session cookie |
| GET | `/drive` | Optional `folderId`. Omit for the root. |
| POST | `/drive` | Multipart fields `file`, `name`, `folderId` |
| POST | `/drive/create` | `folderName` and optional `parentFolderId` |
| GET | `/drive/search` | Name query `q` across active items |
| GET | `/drive/recent`, `/drive/favourite`, `/drive/Trash` | Recent files, starred items or trashed items |
| GET | `/drive/Size`, `/drive/storage` | Account totals or active file metadata |
| PUT | `/drive/move` | `id`, boolean `folder`, destination folder ID `destination` |
| PUT | `/drive/{kind}/rename` | Item ID and `name` |
| PUT | `/drive/{kind}/favourite` | Item ID and boolean `isfavourite` |
| PUT | `/drive/{kind}/temp` | Item ID and `isTemp=true` to trash or `false` to restore |
| DELETE | `/drive/{kind}/delete` | Permanently remove a trashed item and its contents |
| GET | `/drive/cleanup-policy` | Whether automatic cleanup is enabled |

[Drive controller](src/main/java/com/jay21213/opendrive/Controller/DriveController.java) · [Google authentication](src/main/java/com/jay21213/opendrive/Controller/GoogleAuthController.java)

## Data integrity

### Moving a directory

Moving `Projects/Design` into `Archive` changes the path of `Design/Icons/logo.svg`. The API checks ownership of both endpoints, rejects a move into the source subtree and checks for a conflicting name. It then updates descendant paths, including trashed children, and saves the new parent.

Parent IDs support direct listings. Ordered ancestor IDs support breadcrumbs and descendant queries. With transactions enabled, the multi-document move commits together. A standalone MongoDB instance cannot run this transaction. Disabling it risks partial paths if a write fails.

[Move service](src/main/java/com/jay21213/opendrive/Services/MoveService.java) · [Folder validation](src/main/java/com/jay21213/opendrive/Services/FolderService.java)

### Uploads and quotas

New accounts start with 1 GiB. The application limits each upload to 200 MB and the multipart request to 201 MB. Cloudinary account limits may be lower.

1. Check the destination, filename and remaining space. Active files and folders in one directory share a case-insensitive name space.
2. Upload the asset and check the returned size against the remaining quota.
3. Insert the metadata. If acknowledgement fails, look for the saved record before attempting cloud cleanup. An uncertain outcome is logged for reconciliation.

The API calculates usage from file records, including Trash. Writes for the same account are serialized within one JVM. Running multiple instances would require shared coordination to prevent concurrent quota or name checks from racing.

[Upload service](src/main/java/com/jay21213/opendrive/Services/FileItemService.java) · [Queries and usage](src/main/java/com/jay21213/opendrive/Services/DriveQueryService.java)

### Trash retention

Automatic cleanup is disabled by default. When enabled, the job runs daily at **03:00 UTC**. It permanently deletes items with recorded Trash timestamps at least 30 days old, including the contents of expired folders. Previously trashed items may qualify on the first run. Restore anything you need before enabling the job.

Cloudinary and MongoDB cannot share one atomic operation. Permanent deletion marks the item as in progress, removes cloud assets before their metadata and keeps a parent folder until its children are removed. Retry interrupted deletion from Trash. Already purged assets cannot be restored.

[Recursive deletion](src/main/java/com/jay21213/opendrive/Services/DriveCleanupService.java) · [Retention job](src/main/java/com/jay21213/opendrive/Services/TrashRetention.java)

## Tests and limitations

The [19-test suite](src/test/java/com/jay21213/opendrive/OpenDriveApplicationTests.java) covers session boundaries, cross-account operations, duplicate names, quota limits, failure recovery, nested moves, retention and legacy metadata. Run `./mvnw test` from this directory.

Tests use a MongoDB substitute and mocked cloud operations. They exercise path updates with transactions disabled. Verify transaction rollback on a real replica set, Google sign-in in a browser and Cloudinary delivery with disposable files before deployment.

Direct Cloudinary URLs can remain accessible to anyone who has them. Ownership checks protect API calls. Use non-sensitive sample data until private asset delivery is configured.

# OpenDrive

OpenDrive is a personal cloud storage app for organizing files across projects. Find a document by name, move an entire folder without uploading its contents again, or see how much storage you can recover from Trash.

**Java 21 · Spring Boot · MongoDB · Cloudinary · React · Vite**

[Frontend guide](frontend/README.md) · [Backend guide](backend/README.md) · [Run locally](#run-locally)

![My files in OpenDrive with folders, image previews, a project brief and a budget](docs/screenshots/my-files.png)

## From upload to recovery

| When you need to… | OpenDrive lets you… |
| --- | --- |
| Resume a project | Open starred shortcuts and recently updated files from Home. |
| Find a misplaced file | Search across folders, filter by type and open the containing folder from Details. |
| Reorganize a project | Move a nested folder while preserving the files inside it and their storage references. |
| Recover a mistake | Restore files and folders from Trash. A name conflict prompts you to resolve it before restoring. |
| Free up space | Compare usage by file type, sort files by size and permanently remove unwanted items from Trash. |

| Home in dark mode | Storage by file type |
| --- | --- |
| [![Home with starred shortcuts and recent work](docs/screenshots/home.png)](docs/screenshots/home.png) | [![Storage breakdown and files sorted by size](docs/screenshots/storage.png)](docs/screenshots/storage.png) |

[Global search](docs/screenshots/search.png) · [Move a file](docs/screenshots/move-folder.png) · [Preview](docs/screenshots/preview.png) · [Mobile](docs/screenshots/mobile.png)

*Screenshots show the running React app with sample files and simulated API responses.*

## How it works

React sends file operations to a Spring Boot API. Spring Security identifies the signed-in account. MongoDB stores ownership, folder paths and file metadata. Cloudinary stores the file contents.

Three decisions shape how the system behaves.

- **Folder paths.** Each folder records its parent and its ordered ancestors. Moving a folder updates the paths of its descendants, including children in Trash. The underlying assets stay in place.
- **Storage accounting.** The API calculates usage from saved file sizes. A file in Trash still occupies space, so only permanent deletion frees its quota.
- **Interrupted deletion.** A folder stays in Trash until its contents have been removed. If cloud cleanup stops midway, the user can retry the remaining work.

The [backend guide](backend/README.md) explains ownership checks, transactions and recovery. The [frontend guide](frontend/README.md) covers navigation, upload progress and browser configuration.

## Run locally

You need JDK 21, Node.js 22.12 or newer, npm, MongoDB Atlas or a replica set, a Cloudinary account and a Google OAuth web client.

1. Follow the [backend setup](backend/README.md#local-setup) and start the API on port 8080.
2. Follow the [frontend setup](frontend/README.md#local-setup) in a second terminal and open [localhost:5173](http://localhost:5173).
3. Sign in, create a folder and upload a small sample file. Move the folder, search for the file and check its location. Then trash and restore it to verify the workflow.

## Verification and scope

The [backend tests](backend/src/test/java/com/jay21213/opendrive/OpenDriveApplicationTests.java) exercise account isolation, quota limits, nested moves and recovery. The frontend has lint and production build checks. Both guides include the commands.

OpenDrive targets a single backend instance. API operations check ownership, but anyone holding a working direct Cloudinary URL may still retrieve that asset. Use non-sensitive files for demos.
# OpenDrive

# OpenDrive frontend

[Project overview](../README.md) · [Backend API](../backend/README.md)

The React client combines folder navigation, cross-folder search and file previews in a responsive workspace. Vite builds the app. Axios handles authenticated requests and upload progress. Radix UI provides dialogs and menus.

![My files in dark mode with compact folder cards and larger file previews](../docs/screenshots/dark-mode.png)

## Local setup

Start the [backend](../backend/README.md#local-setup) first. Use Node.js 22.12 or newer and npm. From the repository root, run the following commands once.

```sh
cd frontend
npm ci
cp .env.example .env
```

If you already have a local `.env`, keep it and compare it with the [template](.env.example). Set these values before starting Vite.

| Variable | Local value |
| --- | --- |
| `VITE_API_BASE_URL` | `http://localhost:8080` |
| `VITE_GOOGLE_CLIENT_ID` | The same public client ID as the backend's `GOOGLE_CLIENT_ID` |
| `VITE_REDIRECT_URI` | `http://localhost:5173` |

Vite exposes these values to the browser. Keep the Google client secret, MongoDB URI, Cloudinary secret and JWT signing key on the backend.

```sh
npm run dev -- --port 5173 --strictPort
```

Open [http://localhost:5173](http://localhost:5173). Use the same hostname and port for the Google redirect and backend frontend origin. Restart Vite after changing the environment file.

## Working in the app

| View | Behavior |
| --- | --- |
| Home | Shows up to four starred shortcuts and recently updated files. Uploads here go to the root folder. |
| My files | Browse nested folders, follow breadcrumbs, switch layouts or drop files into the open folder. |
| Recent | Lists up to 30 files ordered by modification time by default. Metadata changes can affect this order. |
| Starred | Collects favorite files and folders. Trashing a parent hides its children from this view. |
| Storage | Groups active files by type and estimates Trash usage from the difference between total and active bytes. |
| Trash | Search deleted items, restore them or confirm permanent deletion. Restore the parent first if it is also in Trash. |

### Find a file and open its location

Search matches names across the signed-in account. The type filter narrows the results. Open the three-dot menu and choose **Details → Open location** to return to the containing folder. Within Trash, search stays local to that view.

![Search results for Launch with matching names and containing folders](../docs/screenshots/search.png)

### Upload and preview

The client checks the selected batch against available space, then uploads files sequentially. The server verifies each file. If a batch stops, earlier uploads remain saved. Check the folder before retrying.

Images, audio, video and PDFs have inline preview support. Other formats offer a download. Browser and provider support can affect playback.

[Image preview](../docs/screenshots/preview.png) · [Mobile layout](../docs/screenshots/mobile.png) · [Google sign-in](../docs/screenshots/login.png)

### Keyboard shortcuts

| Key | Action |
| --- | --- |
| `/` or `Ctrl/Cmd + K` | Focus search |
| `V` | Switch between grid and list |
| `F2` | Rename one selected item outside Trash |
| `Ctrl/Cmd + A` | Select the displayed batch |
| `Delete` | Open the deletion confirmation |
| `Esc` | Dismiss a dialog or clear the selection and search |

## Code map

- [OpenDrive.jsx](src/OpenDrive.jsx) coordinates navigation, selection, sorting and uploads. Results appear in batches of 48 on the client.
- [Items.jsx](src/component/Items.jsx) renders cards, list rows, previews and confirmation dialogs.
- [Workspace.jsx](src/component/Workspace.jsx) handles the move picker, details, quick access and storage breakdown.
- [driveApi.js](src/utils/driveApi.js) centralizes requests, credentials, progress callbacks and API errors.
- [AuthContext.jsx](src/context/AuthContext.jsx) restores the session and handles sign-out.

## Checks

From `frontend/`, run these before committing.

```sh
npm run lint
npm run build
```

For a browser check, test both layouts at desktop and phone widths, reload a nested folder, and try a duplicate upload. If sign-in returns to the login page, compare the configured redirect URLs and inspect the response from `GET /google/session`.

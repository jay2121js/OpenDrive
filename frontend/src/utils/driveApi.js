import axios from "axios";
const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || "http://localhost:8080",
  withCredentials: true,
});
api.interceptors.response.use(
  (r) => r.data,
  (e) => {
    const status = e.response?.status;
    if (status === 401 && e.config.url.startsWith("/drive"))
      window.dispatchEvent(new Event("expired"));
    return Promise.reject(
      new Error(
        e.response?.data?.detail ||
          {
            401: "Your session ended. Sign in again.",
            403: "Request blocked. Check the configured frontend origin.",
            404: "This item is no longer available.",
            413: "File exceeds the upload limit.",
            502: "Cloud storage is unavailable. Retry the operation.",
          }[status] ||
          "Could not reach storage. Please try again.",
      ),
    );
  },
);
export const session = () => api.get("/google/session");
export const signOut = () => api.post("/google/logout");
export const usage = () => api.get("/drive/Size");
export const list = (view, id, q) =>
  api.get(
    "/drive" +
      {
        home: "",
        search: "/search",
        recent: "/recent",
        storage: "/storage",
        star: "/favourite",
        trash: "/Trash",
      }[view],
    {
      params: { folderId: id || undefined, q },
    },
  );
export const create = (folderName, parentFolderId) =>
  api.post("/drive/create", null, { params: { folderName, parentFolderId } });
export function update(item, action, name) {
  const kind = item.folder ? "folder" : "file";
  const params = { [kind + "Id"]: item.id };
  const path = "/drive/" + kind + "/";
  if (action === "move")
    return api.put("/drive/move", null, {
      params: { id: item.id, folder: !!item.folder, destination: name },
    });
  if (action === "delete") return api.delete(path + "delete", { params });
  if (action === "rename")
    return api.put(path + "rename", null, { params: { ...params, name } });
  if (action === "star")
    return api.put(path + "favourite", null, {
      params: { ...params, isfavourite: !item.favorite },
    });
  if (!["trash", "restore"].includes(action)) throw Error("Unknown action");
  return api.put(path + "temp", null, {
    params: { ...params, isTemp: action === "trash" },
  });
}
export function upload(file, folderId, progress) {
  const body = new FormData();
  body.append("file", file);
  body.append("name", file.name);
  body.append("folderId", folderId);
  return api.post("/drive", body, {
    onUploadProgress: (e) => progress(Math.floor((e.progress || 0) * 100)),
  });
}
export function bytes(n) {
  if (!n) return "0 B";
  const i = Math.min(4, Math.floor(Math.log(n) / Math.log(1024)));
  return (
    Number((n / 1024 ** i).toFixed(2)) + " " + ["B", "KB", "MB", "GB", "TB"][i]
  );
}
export async function download(item) {
  try {
    const response = await fetch(item.cloudinaryUrl);
    if (!response.ok) throw Error();
    const link = document.createElement("a");
    link.href = URL.createObjectURL(await response.blob());
    link.download = item.name;
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 30000);
  } catch {
    throw Error("Download failed. Check file availability and try again.");
  }
}

export const policy = () => api.get("/drive/cleanup-policy");

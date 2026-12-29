import { useEffect, useState } from "react";
import * as Dialog from "@radix-ui/react-dialog";
import { ChevronRight, Folder, ArrowUp, Star, X } from "lucide-react";
import { list, bytes } from "../utils/driveApi";

import { category } from "../utils/category";
export function Breakdown({ files, storage, filter }) {
  const groups = {};
  for (const item of files) {
    const key = category(item);
    groups[key] = (groups[key] || 0) + (item.size || 0);
  }
  const trashed = Math.max(
    0,
    storage.usedStorage - Object.values(groups).reduce((a, b) => a + b, 0),
  );
  if (trashed) groups.Trash = trashed;
  const colors = [
    "#19ae90",
    "#8884ec",
    "#e1a245",
    "#4b9de3",
    "#eb709b",
    "#9eaeb5",
  ];
  return (
    <section className="breakdown">
      <h2>
        {bytes(storage.usedStorage)}{" "}
        <small>of {bytes(storage.totalStorageLimit)} used</small>
      </h2>
      <div className="segments">
        {Object.entries(groups).map(([key, n], i) => (
          <span
            key={key}
            style={{
              background: colors[i],
              width:
                (100 * n) /
                  Math.max(storage.totalStorageLimit, storage.usedStorage, 1) +
                "%",
            }}
          />
        ))}
      </div>
      <div className="legend">
        {Object.entries(groups).map(([key, n], i) => (
          <button key={key} onClick={() => filter(key)}>
            <i style={{ background: colors[i] }} />
            {key} <b>{bytes(n)}</b>
          </button>
        ))}
      </div>
    </section>
  );
}
export function Quick({ items, action }) {
  return (
    <section className="quick">
      <h2>Quick access</h2>
      {items.length ? (
        <div>
          {items.slice(0, 4).map((i) => (
            <button key={i.id} onClick={() => action("open", i)}>
              <Star size={16} fill="#edb342" color="#edb342" />
              <span>{i.name}</span>
              <ChevronRight size={15} />
            </button>
          ))}
        </div>
      ) : (
        <p>Star files and folders to keep them here.</p>
      )}
      <h2>Recently updated</h2>
    </section>
  );
}
export function ExtraDialog({ modal, close, go, busy, submit }) {
  const item = modal.items[0],
    move = modal.key === "move";
  const [folder, setFolder] = useState(null),
    [error, setError] = useState(""),
    [retry, setRetry] = useState(0);
  const [id, setId] = useState("");
  useEffect(() => {
    if (!move) return;
    let active = true;
    list("home", id)
      .then((f) => {
        if (active) setFolder(f);
      })
      .catch((e) => {
        if (active) setError(e.message);
      });
    return () => {
      active = false;
    };
  }, [id, move, retry]);
  function visit(next) {
    setFolder(null);
    setError("");
    setId(next);
  }
  return (
    <Dialog.Root
      open
      onOpenChange={(v) => {
        if (!v && !busy) close();
      }}
    >
      <Dialog.Portal>
        <Dialog.Overlay className="overlay" />
        <Dialog.Content aria-describedby={undefined} className="dialog extra">
          <Dialog.Title>{move ? "Move to" : "Details"}</Dialog.Title>
          <Dialog.Close
            aria-label="Close"
            className="icon close"
            disabled={busy}
          >
            <X size={18} />
          </Dialog.Close>
          <strong>{item.name}</strong>
          {move ? (
            <>
              {error ? (
                <button
                  onClick={() => {
                    setError("");
                    setRetry((n) => n + 1);
                  }}
                >
                  Retry loading destination
                </button>
              ) : !folder ? (
                <p>Loading folders…</p>
              ) : (
                <>
                  <div className="dest">
                    <button
                      disabled={!id}
                      aria-label="Parent folder"
                      onClick={() =>
                        visit(
                          folder.ancestor?.length > 1
                            ? folder.ancestor.at(-1).id
                            : "",
                        )
                      }
                    >
                      <ArrowUp size={18} />
                    </button>
                    {id ? folder.name : "My files"}
                  </div>
                  <div className="folderOptions">
                    {folder.folders.map((f) => (
                      <button
                        disabled={item.folder && f.id === item.id}
                        onClick={() => visit(f.id)}
                        key={f.id}
                      >
                        <Folder size={17} />
                        {f.name}
                        <ChevronRight size={16} />
                      </button>
                    ))}
                    {!folder.folders.length && <p>No subfolders</p>}
                  </div>
                </>
              )}
              <footer>
                <Dialog.Close disabled={busy}>Cancel</Dialog.Close>
                <button
                  className="primary"
                  disabled={
                    busy ||
                    !folder ||
                    folder.id === item.parentId ||
                    folder.id === item.id
                  }
                  onClick={() => submit("move", [item], folder.id)}
                >
                  Move here
                </button>
              </footer>
            </>
          ) : (
            <>
              <dl>
                {Object.entries({
                  Type: item.folder ? "Folder" : item.mimeType || "File",
                  Size: item.folder ? item.items + " items" : bytes(item.size),
                  Location: item.location || "My files",
                  Created:
                    item.createdAt && new Date(item.createdAt).toLocaleString(),
                  Modified:
                    item.updatedAt && new Date(item.updatedAt).toLocaleString(),
                }).map(
                  ([key, v]) =>
                    v && (
                      <div key={key}>
                        <dt>{key}</dt>
                        <dd>{v}</dd>
                      </div>
                    ),
                )}
              </dl>
              <footer>
                <button
                  className="primary"
                  onClick={() => {
                    close();
                    go("home", item.parentId);
                  }}
                >
                  Open location
                </button>
              </footer>
            </>
          )}
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}

import { createWorkspaceCache } from "./utils/driveCache";
import { category, kinds } from "./utils/category";
import { House, Clock3, ChartPie } from "lucide-react";
import { Breakdown, Quick, ExtraDialog } from "./component/Workspace";
import { useState, useRef, useEffect, useCallback } from "react";
import {
  FolderClosed,
  Star,
  Trash2,
  HardDrive,
  Search,
  Upload,
  FolderPlus,
  LayoutGrid,
  List,
  Menu,
  X,
  LogOut,
  CloudUpload,
  ChevronRight,
  RotateCcw,
  ArrowDownUp,
  RefreshCw,
  Moon,
  Sun,
  LoaderCircle,
  PenLine,
  FolderSearch,
} from "lucide-react";
import { toast } from "sonner";
import { useAuth } from "./context/useAuth";
import { Item, Modal } from "./component/Items";
import * as api from "./utils/driveApi";

const tabs = {
  dashboard: ["Home", House],
  home: ["My files", FolderClosed],
  recent: ["Recent", Clock3],
  star: ["Starred", Star],
  storage: ["Storage", ChartPie],
  trash: ["Trash", Trash2],
};
const route = () => {
  const [view, id] = location.hash.slice(1).split("/");
  return {
    view: Object.hasOwn(tabs, view) ? view : "dashboard",
    id: view === "home" ? id : undefined,
  };
};
const safeMessage = (e) => e.message || "Please try again.";
export default function OpenDrive() {
  const [cache] = useState(createWorkspaceCache);
  const storageSerial = useRef(0);
  const { user, logout } = useAuth();
  const [{ view, id }, setRoute] = useState(route);
  const [page, setPage] = useState(null),
    [storage, setStorage] = useState(null);
  const [error, setError] = useState(""),
    [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false),
    [progress, setProgress] = useState(null);
  const [drawer, setDrawer] = useState(false),
    [drag, setDrag] = useState(false);
  const [query, setQuery] = useState(""),
    [sort, setSort] = useState("name");
  const [grid, setGrid] = useState(() => localStorage.layout !== "list");
  const [dark, setDark] = useState(() => localStorage.theme === "dark");
  const [selected, setSelected] = useState([]),
    [modal, setModal] = useState(null);
  const input = useRef(),
    search = useRef(),
    serial = useRef(0),
    current = useRef();
  const [kind, setKind] = useState("All types"),
    [limit, setLimit] = useState(48),
    [auto, setAuto] = useState(false);
  const globalSearch = !!query.trim() && view !== "trash";
  const dashboard = view === "dashboard" && !globalSearch;
  useEffect(() => {
    if (view !== "trash") return;
    api
      .policy()
      .then((v) => setAuto(v === true))
      .catch(() => {});
  }, [view]);
  const home = view === "home" && !globalSearch,
    trash = view === "trash";
  useEffect(() => {
    document.documentElement.dataset.theme = dark ? "dark" : "light";
    localStorage.theme = dark ? "dark" : "light";
  }, [dark]);
  useEffect(() => {
    localStorage.layout = grid ? "grid" : "list";
  }, [grid]);
  const load = useCallback(async () => {
    const seq = ++serial.current;
    setError("");
    setSelected([]);
    const usageSeq = ++storageSerial.current;
    const usage = cache.usage.read("usage", api.usage);
    if (usage.pending) {
      usage.pending.then(
        (data) => { if (usageSeq === storageSerial.current) setStorage(data); },
        () => { if (usageSeq === storageSerial.current) setStorage(null); },
      );
    } else setStorage(usage.value);

    function read(tab, folder) {
      return cache.pages.read(JSON.stringify([tab, folder]), () => api.list(tab, folder));
    }
    const listing = globalSearch
      ? { pending: api.list("search", undefined, query.trim()) }
      : dashboard ? read("recent") : read(view, id);
    const stars = dashboard ? read("star") : null;
    function display(data, favorites) {
      if (!dashboard) return data;
      return {
        ...data,
        quick: [
          ...favorites.folders.map((f) => ({ ...f, folder: true })),
          ...favorites.fileItems,
        ],
      };
    }
    try {
      const cached = listing.value && (!stars || stars.value);
      setLoading(!cached);
      setPage(cached ? display(listing.value, stars?.value) : null);
      if (!listing.pending && !stars?.pending) return;
      const [data, favorites] = await Promise.all([
        listing.pending ?? listing.value,
        stars?.pending ?? stars?.value,
      ]);
      if (seq === serial.current) setPage(display(data, favorites));
    } catch (e) {
      if (seq === serial.current) {
        setPage(null);
        setError(safeMessage(e));
      }
    } finally {
      if (seq === serial.current) setLoading(false);
    }
  }, [cache, view, id, query, globalSearch, dashboard]);

  function refresh(includeStorage = true) {
    cache.pages.clear();
    if (includeStorage) cache.usage.clear();
    current.current();
  }
  useEffect(() => {
    ++serial.current;
    current.current = load;
    const timer = globalSearch ? setTimeout(load, 230) : undefined;
    if (!globalSearch) load();
    function change() {
      setDrawer(false);
      setModal(null);
      setLoading(true);
      setPage(null);
      setQuery("");
      setKind("All types");
      setLimit(48);
      setSort("name");
      setRoute(route());
    }
    window.addEventListener("hashchange", change);
    return () => {
      clearTimeout(timer);
      window.removeEventListener("hashchange", change);
    };
  }, [load, globalSearch]);
  function go(tab, folder) {
    setKind("All types");
    setLimit(48);
    setDrawer(false);
    setSelected([]);
    setQuery("");
    const hash = "#" + tab + (folder && folder !== user.id ? "/" + folder : "");
    if (location.hash !== hash) location.hash = hash;
    else if (!query) load();
  }
  const folderList = (page?.folders || []).map((f) => ({ ...f, folder: true }));
  const items = [...folderList, ...(page?.fileItems || [])].filter(
    (i) =>
      (kind === "All types" || category(i) === kind) &&
      i.name.toLowerCase().includes(query.toLowerCase().trim()),
  );
  const order =
    sort === "name" && !globalSearch && (dashboard || view === "recent")
      ? "modified"
      : sort === "name" && !globalSearch && view === "storage"
        ? "size"
        : sort === "alpha"
          ? "name"
          : sort;
  items.sort(
    (a, b) =>
      Number(!!b.folder) - Number(!!a.folder) ||
      (order === "size"
        ? (b.size || 0) - (a.size || 0)
        : order === "modified"
          ? new Date(b.updatedAt || b.createdAt || 0) -
            new Date(a.updatedAt || a.createdAt || 0)
          : a.name.localeCompare(b.name, undefined, { numeric: true })),
  );
  const chosen = items.slice(0, limit).filter((i) => selected.includes(i.id));
  const title = globalSearch
    ? "Search results"
    : home && id && id !== user.id
      ? page?.name || "Folder"
      : tabs[view][0];
  const ready = (dashboard || home) && page && !loading && !busy;
  const free = storage
    ? Math.max(0, storage.totalStorageLimit - storage.usedStorage)
    : null;
  const percent = storage
    ? Math.min(
        100,
        storage.totalStorageLimit
          ? (100 * storage.usedStorage) / storage.totalStorageLimit
          : 100,
      )
    : 0;
  const full = free === 0;
  async function submit(key, targets, name) {
    if (busy) return;
    setBusy(true);
    let done = 0;
    try {
      if (key === "create") await api.create(name, page.id);
      else
        for (const item of targets) {
          if (key === "download") await api.download(item);
          else await api.update(item, key, name);
          done++;
        }
      if (key !== "download") {
        if (key === "create" || key === "rename") setQuery("");
        if (key === "create" && dashboard) go("home");
        setModal(null);
        toast.success(
          {
            create: "Folder created",
            move: "Moved successfully",
            rename: "Name updated",
            trash: "Moved to Trash",
            restore: "Restored",
            delete: "Permanently deleted",
            star: targets[0]?.favorite
              ? "Removed from Starred"
              : "Added to Starred",
          }[key],
        );
      }
    } catch (e) {
      if (done || key === "delete") setModal(null);
      toast.error((done ? done + " completed. " : "") + safeMessage(e));
    } finally {
      setBusy(false);
      if (key !== "download") refresh(key === "delete");
    }
  }
  function action(key, item) {
    if (busy) return;
    const targets = item ? [item] : chosen;
    if (key === "open" && item.folder) {
      if (!trash) go("home", item.id);
      return;
    }
    if (
      [
        "open",
        "rename",
        "create",
        "delete",
        "trash",
        "move",
        "details",
      ].includes(key)
    )
      setModal({ key, items: key === "create" ? [] : targets });
    else submit(key, targets);
  }
  async function uploadFiles(list) {
    if (!ready || !list.length) return;
    const queue = Array.from(list);
    if (free !== null && queue.reduce((a, f) => a + f.size, 0) > free) {
      toast.error(
        "Not enough space. " +
          api.bytes(free) +
          " available. Empty items from Trash or select fewer files.",
      );
      return;
    }
    setBusy(true);
    let count = 0;
    try {
      for (const file of queue) {
        const show = (p) =>
          setProgress({
            name: file.name,
            count: count + 1,
            total: queue.length,
            p,
          });
        show(0);
        await api.upload(file, page.id, show);
        count++;
      }
      setQuery("");
      toast.success(count === 1 ? "File uploaded" : count + " files uploaded");
    } catch (e) {
      toast.error(
        count + " of " + queue.length + " uploaded. " + safeMessage(e),
      );
    } finally {
      setProgress(null);
      setBusy(false);
      refresh();
    }
  }
  useEffect(() => {
    function keydown(e) {
      if (modal || busy || document.querySelector('[role="menu"]')) return;
      if (e.key === "Escape") {
        setSelected([]);
        setDrawer(false);
        setQuery("");
        search.current?.blur();
        return;
      }
      if (["INPUT", "SELECT", "TEXTAREA"].includes(e.target.tagName)) return;
      const mod = e.metaKey || e.ctrlKey;
      if ((mod && e.key === "k") || e.key === "/") {
        e.preventDefault();
        search.current.focus();
      }
      if (mod && e.key === "a") {
        e.preventDefault();
        setSelected(items.slice(0, limit).map((i) => i.id));
      }
      if (e.key === "F2" && chosen.length === 1 && !trash) action("rename");
      if (e.key === "Delete" && chosen.length)
        action(trash ? "delete" : "trash");
      if (e.key === "v" && !mod) setGrid((g) => !g);
      if (mod && ready && ["u", "n"].includes(e.key)) {
        e.preventDefault();
        if (e.key === "n") action("create");
        else if (!full) input.current.click();
      }
    }
    window.addEventListener("keydown", keydown);
    return () => window.removeEventListener("keydown", keydown);
  });
  function entry(i, isGrid) {
    return (
      <Item
        key={i.id}
        item={{ ...i, showPath: !home && !trash }}
        grid={isGrid}
        selected={selected.includes(i.id)}
        trash={trash}
        disabled={busy}
        action={action}
        toggle={() =>
          setSelected((prev) =>
            prev.includes(i.id)
              ? prev.filter((x) => x !== i.id)
              : [...prev, i.id],
          )
        }
      />
    );
  }
  return (
    <div
      className="shell"
      onDragOver={(e) => {
        e.preventDefault();
        if (ready && !modal) setDrag(true);
      }}
      onDrop={(e) => {
        e.preventDefault();
        setDrag(false);
        if (!modal) uploadFiles(e.dataTransfer.files);
      }}
      onDragLeave={(e) => {
        if (!e.relatedTarget) setDrag(false);
      }}
    >
      {drawer && (
        <button
          aria-label="Dismiss navigation"
          className="shade"
          onClick={() => setDrawer(false)}
        />
      )}
      <aside className={drawer ? "shown" : ""}>
        <div className="brand">
          <img src="/mark.svg" alt="" />
          OpenDrive
          <button
            className="icon mobile"
            aria-label="Close navigation"
            onClick={() => setDrawer(false)}
          >
            <X />
          </button>
        </div>
        <div className="caption">Workspace</div>
        <nav>
          {Object.entries(tabs).map(([key, [label, _Icon]]) => (
            <button
              key={key}
              aria-current={view === key ? "page" : undefined}
              onClick={() => go(key)}
            >
              <_Icon size={19} />
              {label}
            </button>
          ))}
        </nav>
        <div className="usage">
          <button onClick={() => go("storage")}>
            <HardDrive size={17} />
            Space used
          </button>
          {storage ? (
            <>
              <progress
                aria-label="Storage used"
                value={percent}
                max="100"
                className={percent >= 90 ? "warn" : ""}
              />
              <small>
                {api.bytes(storage.usedStorage)} of{" "}
                {api.bytes(storage.totalStorageLimit)} used
              </small>
            </>
          ) : (
            <button onClick={() => refresh()}>Refresh storage</button>
          )}
        </div>
        <div className="profile">
          <span className="avatar">
            {(user.name || user.email || "?").slice(0, 1).toUpperCase()}
          </span>
          <div>
            <b>{user.name || "Personal"}</b>
            <small>{user.email}</small>
          </div>
          <button
            disabled={busy}
            className="icon"
            aria-label="Sign out"
            title="Sign out"
            onClick={logout}
          >
            <LogOut size={18} />
          </button>
        </div>
      </aside>
      <main>
        <header>
          <button
            className="mobile icon"
            aria-label="Open navigation"
            onClick={() => setDrawer(true)}
          >
            <Menu />
          </button>
          <div className="search">
            <Search size={18} />
            <input
              ref={search}
              maxLength={255}
              aria-label={trash ? "Search Trash" : "Search all files"}
              placeholder={
                trash ? "Search Trash" : "Search all files and folders"
              }
              value={query}
              onChange={(e) => {
                setLimit(48);
                setKind("All types");
                setQuery(e.target.value);
                setSelected([]);
              }}
            />
            {query ? (
              <button aria-label="Clear search" onClick={() => setQuery("")}>
                <X size={15} />
              </button>
            ) : (
              <kbd>⌘ K</kbd>
            )}
          </div>
          <button
            className="icon"
            disabled={busy || loading}
            aria-label="Refresh"
            title="Refresh"
            onClick={() => refresh()}
          >
            <RefreshCw size={17} />
          </button>
          <button
            className="icon"
            aria-label="Toggle theme"
            title="Toggle theme"
            onClick={() => setDark(!dark)}
          >
            {dark ? <Sun size={19} /> : <Moon size={19} />}
          </button>
        </header>
        <section className="workspace">
          {home && id && id !== user.id && (
            <div className="crumbs">
              <button onClick={() => go("home")}>My files</button>
              {page?.ancestor
                ?.filter((a) => a.id !== user.id)
                .map((a) => (
                  <span key={a.id}>
                    <ChevronRight size={15} />
                    <button onClick={() => go("home", a.id)}>{a.name}</button>
                  </span>
                ))}
              <ChevronRight size={15} />
            </div>
          )}
          <div className="heading">
            <div>
              <h1>{title}</h1>
              <small>
                {loading
                  ? "Loading…"
                  : error
                    ? "Unable to load"
                    : query
                      ? items.length + " results"
                      : trash
                        ? auto
                          ? "Trash is permanently deleted after 30 days, including folder contents."
                          : "Items here still use storage."
                        : items.length +
                          " item" +
                          (items.length === 1 ? "" : "s")}
              </small>
            </div>
            {(dashboard || home) && (
              <div className="actions">
                <button
                  className="secondary"
                  disabled={!ready}
                  onClick={() => action("create")}
                >
                  <FolderPlus size={17} />
                  New folder
                </button>
                <button
                  className="primary"
                  disabled={!ready || full}
                  onClick={() => input.current.click()}
                >
                  <Upload size={17} />
                  Upload
                </button>
                <input
                  ref={input}
                  type="file"
                  multiple
                  hidden
                  onChange={(e) => {
                    uploadFiles(e.target.files);
                    e.target.value = "";
                  }}
                />
              </div>
            )}
          </div>
          {home && storage && percent >= 90 && (
            <div className="notice">
              {full ? "Storage full" : api.bytes(free) + " left"}. Permanently
              delete items from Trash to free space.
            </div>
          )}
          {progress && (
            <div role="status" className="transfer">
              <LoaderCircle className="spin" size={17} />
              <span>
                {progress.count}/{progress.total} · {progress.name}
              </span>
              <b>{progress.p === 100 ? "Saving…" : progress.p + "%"}</b>
              <progress value={progress.p} max="100" />
            </div>
          )}
          {dashboard && page && !loading && (
            <Quick items={page.quick || []} action={action} />
          )}
          {view === "storage" && !globalSearch && storage && page && (
            <Breakdown
              files={page.fileItems}
              storage={storage}
              filter={(k) => {
                if (k === "Trash") go("trash");
                else {
                  setKind(k);
                  setSelected([]);
                }
              }}
            />
          )}
          {chosen.length ? (
            <div className="toolbar selection">
              <button
                className="icon"
                aria-label="Clear selection"
                onClick={() => setSelected([])}
              >
                <X size={16} />
              </button>
              {chosen.length} selected
              {chosen.length === 1 && !trash && (
                <button onClick={() => action("rename")}>
                  <PenLine size={16} />
                  Rename
                </button>
              )}
              {!trash && chosen.length > 1 && (
                <button
                  onClick={() =>
                    submit(
                      "star",
                      chosen.filter(
                        (i) =>
                          Boolean(i.favorite) ===
                          chosen.every((x) => x.favorite),
                      ),
                    )
                  }
                >
                  <Star size={16} />
                  {chosen.every((x) => x.favorite) ? "Unstar" : "Star"}
                </button>
              )}
              {trash && (
                <button onClick={() => action("restore")}>
                  <RotateCcw size={16} />
                  Restore
                </button>
              )}
              <button
                className="danger"
                onClick={() => action(trash ? "delete" : "trash")}
              >
                <Trash2 size={16} />
                {trash ? "Delete forever" : "Trash"}
              </button>
            </div>
          ) : (
            <div className="toolbar">
              <label>
                <ArrowDownUp size={15} />
                <select
                  aria-label="Sort by"
                  value={order === "name" ? "alpha" : order}
                  onChange={(e) => setSort(e.target.value)}
                >
                  <option value="alpha">Name A–Z</option>
                  <option value="modified">Last modified</option>
                  <option value="size">Largest files</option>
                </select>
              </label>
              <select
                className="typeFilter"
                aria-label="File type"
                value={kind}
                onChange={(e) => {
                  setKind(e.target.value);
                  setLimit(48);
                }}
              >
                {["All types", ...kinds].map((k) => (
                  <option key={k}>{k}</option>
                ))}
              </select>
              <div className="switch">
                <button
                  aria-label="List view"
                  aria-pressed={!grid}
                  onClick={() => setGrid(false)}
                >
                  <List size={17} />
                </button>
                <button
                  aria-label="Grid view"
                  aria-pressed={grid}
                  onClick={() => setGrid(true)}
                >
                  <LayoutGrid size={16} />
                </button>
              </div>
            </div>
          )}
          {error ? (
            <div className="empty" role="alert">
              <FolderSearch />
              <h2>{error}</h2>
              <button className="secondary" onClick={() => refresh()}>
                Retry
              </button>
              <button onClick={() => go("home")}>My files</button>
            </div>
          ) : loading ? (
            <div className="skeleton" aria-label="Loading files">
              {[1, 2, 3, 4].map((i) => (
                <div key={i} />
              ))}
            </div>
          ) : !items.length ? (
            <div className="empty">
              <div className="emptyArt">
                {query ? (
                  <FolderSearch />
                ) : trash ? (
                  <Trash2 />
                ) : home ? (
                  <CloudUpload />
                ) : (
                  <Star />
                )}
              </div>
              <h2>
                {query || kind !== "All types"
                  ? "No matching items"
                  : home
                    ? "This folder is empty"
                    : trash
                      ? "Trash is empty"
                      : view === "star"
                        ? "No starred items yet"
                        : "No files yet"}
              </h2>
              <p>
                {query
                  ? "Try a different search."
                  : home
                    ? "Drop files here or use the Upload button."
                    : trash
                      ? "Deleted files and folders will appear here."
                      : view === "star"
                        ? "Select the star beside a file or folder to find it here."
                        : "Upload a file in My files to get started."}
              </p>
            </div>
          ) : grid ? (
            <>
              {[true, false].map((folder) => {
                const group = items
                  .slice(0, limit)
                  .filter((i) => !!i.folder === folder);
                return group.length ? (
                  <section key={String(folder)} className="group">
                    {!dashboard && <h2>{folder ? "Folders" : "Files"}</h2>}
                    <div
                      className={folder ? "tiles directories" : "tiles assets"}
                    >
                      {group.map((i) => entry(i, true))}
                    </div>
                  </section>
                ) : null;
              })}
            </>
          ) : (
            <div className="fileTable">
              <div className="row columns">
                <input
                  type="checkbox"
                  aria-label="Select all"
                  checked={chosen.length === Math.min(limit, items.length)}
                  onChange={(e) =>
                    setSelected(e.target.checked ? items.map((i) => i.id) : [])
                  }
                />
                <span>Name</span>
                <span className="meta">Size</span>
                <span className="date">Modified</span>
              </div>
              {items.slice(0, limit).map((i) => entry(i, false))}
            </div>
          )}
          {!loading && items.length > limit && (
            <button
              className="secondary next"
              onClick={() => setLimit(limit + 48)}
            >
              Show more ({items.length - limit})
            </button>
          )}
        </section>
      </main>
      {modal && ["move", "details"].includes(modal.key) ? (
        <ExtraDialog
          modal={modal}
          go={go}
          submit={submit}
          busy={busy}
          close={() => setModal(null)}
        />
      ) : (
        modal && (
          <Modal
            modal={modal}
            busy={busy}
            close={() => setModal(null)}
            submit={submit}
          />
        )
      )}
      {drag && (
        <div className="drop">
          <CloudUpload size={42} />
          Drop files to upload
        </div>
      )}
    </div>
  );
}

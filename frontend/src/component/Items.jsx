import { FolderInput, Info, Maximize2, Minimize2 } from "lucide-react";
import * as Menu from "@radix-ui/react-dropdown-menu";
import * as Dialog from "@radix-ui/react-dialog";
import { useState } from "react";
import {
  Star,
  Ellipsis,
  Trash2,
  Download,
  PenLine,
  RotateCcw,
  File,
  FileText,
  Image,
  Film,
  Music,
  Sheet,
  Archive,
  X,
  FolderOpen,
  Eye,
  Check,
} from "lucide-react";
import { bytes } from "../utils/driveApi";

function symbol(item) {
  const mime = item.mimeType || "";
  if (mime.startsWith("image/")) return [Image, "purple"];
  if (mime.startsWith("video/")) return [Film, "rose"];
  if (mime.startsWith("audio/")) return [Music, "pink"];
  if (mime.includes("pdf")) return [FileText, "red"];
  if (/sheet|csv|excel/.test(mime)) return [Sheet, "green"];
  if (/zip|compressed|archive/.test(mime)) return [Archive, "gold"];
  if (/text|word|document/.test(mime)) return [FileText, "blue"];
  return [File, "blue"];
}
function Glyph({ item }) {
  const [Icon, color] = symbol(item);
  return item.folder ? (
    <span className="folderIcon" />
  ) : (
    <span className={"glyph " + color}>
      <Icon size={21} />
    </span>
  );
}
export function Item({
  item,
  grid,
  trash,
  selected,
  toggle,
  action,
  disabled,
}) {
  const [open, setOpen] = useState(false);
  const options = trash
    ? [
        [RotateCcw, "Restore", "restore"],
        [Trash2, "Delete forever", "delete"],
      ]
    : [
        [
          item.folder ? FolderOpen : Eye,
          item.folder ? "Open" : "Preview",
          "open",
        ],
        [PenLine, "Rename", "rename"],
        [FolderInput, "Move to", "move"],
        [Info, "Details", "details"],
        [Star, item.favorite ? "Unstar" : "Star", "star"],
        ...(!item.folder ? [[Download, "Download", "download"]] : []),
        [Trash2, "Move to Trash", "trash"],
      ];
  const date = item.updatedAt || item.createdAt;
  const size = item.folder
    ? item.items + " item" + (item.items === 1 ? "" : "s")
    : bytes(item.size);
  return (
    <article
      className={
        "item " +
        (item.folder ? "directory " : "asset ") +
        (grid ? "tile " : "row ") +
        (selected ? "selected" : "")
      }
      onContextMenu={(e) => {
        e.preventDefault();
        if (!disabled) setOpen(true);
      }}
    >
      <button
        className={"tick " + (selected ? "checked" : "")}
        aria-pressed={selected}
        aria-label={"Select " + item.name}
        onClick={toggle}
      >
        {selected && <Check size={13} />}
      </button>
      <button
        className="entry"
        disabled={trash && item.folder}
        onClick={() => action("open", item)}
        title={item.name}
      >
        {grid && !item.folder && item.mimeType?.startsWith("image/") ? (
          <Thumb item={item} />
        ) : (
          <Glyph item={item} />
        )}
        <span className="label">
          {item.name}
          {item.showPath && <small className="path">{item.location}</small>}
        </span>
      </button>
      <span className="meta">{size}</span>
      <span className="date">
        {date
          ? new Date(date).toLocaleDateString("en-GB", {
              day: "numeric",
              month: "short",
              year: "numeric",
            })
          : "—"}
      </span>
      {!trash && (
        <button
          disabled={disabled}
          className={"icon star " + (item.favorite ? "on" : "")}
          aria-label={(item.favorite ? "Unstar " : "Star ") + item.name}
          onClick={() => action("star", item)}
        >
          <Star size={17} fill={item.favorite ? "currentColor" : "none"} />
        </button>
      )}
      <Menu.Root open={open} onOpenChange={setOpen}>
        <Menu.Trigger
          aria-label={"Actions for " + item.name}
          className="icon more"
          disabled={disabled}
        >
          <Ellipsis size={19} />
        </Menu.Trigger>
        <Menu.Portal>
          <Menu.Content
            className="dropdown"
            align="end"
            collisionPadding={10}
            sideOffset={5}
            onCloseAutoFocus={(e) => e.preventDefault()}
          >
            {options.map(([_Icon, label, key]) => (
              <Menu.Item
                className={key === "trash" || key === "delete" ? "danger" : ""}
                key={key}
                onSelect={() => action(key, item)}
              >
                <_Icon size={16} />
                {label}
              </Menu.Item>
            ))}
          </Menu.Content>
        </Menu.Portal>
      </Menu.Root>
    </article>
  );
}
function Thumb({ item }) {
  const [failed, setFailed] = useState(false);
  return failed || !item.cloudinaryUrl ? (
    <Glyph item={item} />
  ) : (
    <img
      className="thumb"
      loading="lazy"
      src={item.cloudinaryUrl}
      alt=""
      onError={() => setFailed(true)}
    />
  );
}
function Preview({ item }) {
  const [failed, setFailed] = useState(false);
  const mime = item.mimeType || "";
  const source = { src: item.cloudinaryUrl, onError: () => setFailed(true) };
  if (!failed && source.src) {
    if (mime.startsWith("image/")) return <img {...source} alt={item.name} />;
    if (mime.startsWith("audio/")) return <audio {...source} controls />;
    if (mime.startsWith("video/")) return <video {...source} controls />;
    if (mime === "application/pdf")
      return <iframe title={item.name} {...source} />;
  }
  return (
    <div className="noPreview">
      <Glyph item={item} />
      <p>Preview unavailable. Download this file to open it.</p>
    </div>
  );
}
export function Modal({ modal, close, submit, busy }) {
  const { key, items } = modal;
  const [expanded, setExpanded] = useState(false);
  const first = items[0];
  const [name, setName] = useState(key === "rename" ? first.name : "");
  const naming = ["rename", "create"].includes(key);
  const subject =
    items.length === 1 ? "“" + first.name + "”" : items.length + " items";
  const title = {
    rename: "Rename " + (first?.folder ? "folder" : "file"),
    create: "New folder",
    delete: "Delete forever?",
    trash: "Move to Trash?",
    open: first?.name,
  }[key];
  const invalid =
    naming &&
    (!name.trim() || /[\\/]/.test(name) || [".", ".."].includes(name.trim()));
  return (
    <Dialog.Root
      open
      onOpenChange={(v) => {
        if (!v && !busy) close();
      }}
    >
      <Dialog.Portal>
        <Dialog.Overlay className="overlay" />
        <Dialog.Content
          aria-describedby={undefined}
          className={
            "dialog " +
            (key === "open" ? (expanded ? "preview expanded" : "preview") : "")
          }
        >
          <Dialog.Title>{title}</Dialog.Title>
          {key === "open" && (
            <button
              className="icon expand"
              aria-label="Toggle full screen"
              onClick={() => setExpanded(!expanded)}
            >
              {expanded ? <Minimize2 size={17} /> : <Maximize2 size={17} />}
            </button>
          )}
          <Dialog.Close
            disabled={busy}
            aria-label="Close"
            className="icon close"
          >
            <X size={19} />
          </Dialog.Close>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (!invalid && !busy)
                submit(key === "open" ? "download" : key, items, name.trim());
            }}
          >
            {naming && (
              <label>
                Name
                <input
                  autoFocus
                  maxLength={255}
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  onFocus={(e) => {
                    e.target.select();
                  }}
                  placeholder="Enter a name"
                />
              </label>
            )}
            {invalid && name && (
              <p className="danger">
                Enter a valid name without path separators.
              </p>
            )}
            {key === "open" && (
              <div className="media">
                <Preview item={first} />
              </div>
            )}
            {key === "delete" && (
              <p>
                Permanently delete {subject} and any contents? This cannot be
                undone.
              </p>
            )}
            {key === "trash" && (
              <p>
                Move {subject} to Trash? You can restore it later. It will still
                count toward your storage.
              </p>
            )}
            <footer>
              <Dialog.Close disabled={busy} type="button">
                {key === "open" ? "Close" : "Cancel"}
              </Dialog.Close>
              <button
                type="submit"
                className={
                  ["trash", "delete"].includes(key) ? "destructive" : "primary"
                }
                disabled={busy || invalid}
              >
                {busy
                  ? "Working…"
                  : {
                      rename: "Save",
                      create: "Create folder",
                      delete: "Delete forever",
                      trash: "Move to Trash",
                      open: "Download",
                    }[key]}
              </button>
            </footer>
          </form>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}

export function category(item) {
  if (item.folder) return "Folders";
  const m = item.mimeType || "";
  if (m.startsWith("image/")) return "Images";
  if (m.startsWith("video/")) return "Videos";
  if (m.startsWith("audio/")) return "Audio";
  if (/pdf|text|office|word|excel|presentation|sheet/.test(m))
    return "Documents";
  return "Other";
}
export const kinds = [
  "Folders",
  "Documents",
  "Images",
  "Videos",
  "Audio",
  "Other",
];

export const formatDateTime = (value) => {
  if (!value) return "-";

  if (value instanceof Date && !Number.isNaN(value.getTime())) {
    return formatParts(value);
  }

  const raw = String(value).trim();
  if (!raw) return "-";

  const normalized = raw.includes("T") ? raw : raw.replace(" ", "T");
  const parsed = new Date(normalized);
  if (!Number.isNaN(parsed.getTime())) {
    return formatParts(parsed);
  }

  return raw.replace("T", " ").slice(0, 16);
};

export const formatDate = (value) => {
  const text = formatDateTime(value);
  return text === "-" ? text : text.slice(0, 10);
};

const pad = (num) => String(num).padStart(2, "0");

const formatParts = (date) => {
  const year = date.getFullYear();
  const month = pad(date.getMonth() + 1);
  const day = pad(date.getDate());
  const hour = pad(date.getHours());
  const minute = pad(date.getMinutes());
  return `${year}-${month}-${day} ${hour}:${minute}`;
};

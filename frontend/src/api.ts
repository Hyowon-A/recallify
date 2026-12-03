import { useQuery } from "@tanstack/react-query";
import { fetchWithAuth } from "./auth";
import { API_BASE_URL } from "./config";
import { responseError } from "./error";

/** GET an authenticated API path such as "/folder/my" and parse the JSON. */
export async function getJson<T>(path: string, signal?: AbortSignal): Promise<T> {
  const res = await fetchWithAuth(`${API_BASE_URL}${path}`, { signal });
  if (!res.ok) throw new Error(await responseError(res));
  return res.json();
}

export type Folder = {
  id: string;
  publicId: string;
  title: string;
  isPublic: boolean;
  mcqSetCount: number;
  flashSetCount: number;
};

type ApiFolder = Omit<Folder, "id"> & { id: string | number };

// Shared by the dashboard and the folder page, so going back to a folder
// already knows its title from the cache.
export function useFolders() {
  return useQuery({
    queryKey: ["folders"],
    queryFn: ({ signal }) => getJson<ApiFolder[]>("/folder/my", signal),
    select: (all): Folder[] =>
      all.map((f) => ({
        id: String(f.id),
        publicId: f.publicId,
        title: f.title,
        isPublic: Boolean(f.isPublic),
        mcqSetCount: Number(f.mcqSetCount ?? 0),
        flashSetCount: Number(f.flashSetCount ?? 0),
      })),
  });
}

import { useEffect, useState } from "react";
import FolderCard, { type Folder } from "../components/FolderCard";
import { EmptyState, ErrorState, SkeletonGrid } from "../components/PageState";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { errorMessage, isAbortError } from "../error";

type ApiFolder = {
  id: string | number;
  publicId: string;
  title: string;
  isPublic: boolean;
  mcqSetCount: number;
  flashSetCount: number;
};

export default function PublicLibrary() {
  const [folders, setFolders] = useState<Folder[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  const mapFolder = (folder: ApiFolder): Folder => ({
    id: String(folder.id),
    publicId: folder.publicId,
    title: folder.title,
    isPublic: Boolean(folder.isPublic),
    mcqSetCount: Number(folder.mcqSetCount ?? 0),
    flashSetCount: Number(folder.flashSetCount ?? 0),
  });

  useEffect(() => {
    const ctl = new AbortController();

    async function fetchFolders() {
      try {
        setError(null);
        setFolders(null);
        setIsLoading(true);

        const res = await fetchWithAuth(`${API_BASE_URL}/folder/public`, {
          signal: ctl.signal,
        });
        if (!res.ok) throw new Error(await res.text());

        const all: ApiFolder[] = await res.json();
        setFolders(all.map(mapFolder));
        setIsLoading(false);
      } catch (e: unknown) {
        if (!isAbortError(e)) {
          setError(errorMessage(e, "Failed to load public folders"));
          setFolders([]);
          setIsLoading(false);
        }
      }
    }

    fetchFolders();
    return () => ctl.abort();
  }, []);

  const totalFolders = folders?.length ?? 0;
  const totalMcqSets = (folders ?? []).reduce(
    (sum, folder) => sum + folder.mcqSetCount,
    0,
  );
  const totalFlashSets = (folders ?? []).reduce(
    (sum, folder) => sum + folder.flashSetCount,
    0,
  );

  return (
    <div className="space-y-6 pb-8">
      <header>
        <h1 className="page-title">Public Library</h1>
        {!isLoading && !error && (
          <p className="mt-1 text-sm text-slate-600">
            {totalFolders} {totalFolders === 1 ? "folder" : "folders"} · {totalMcqSets} MCQ ·{" "}
            {totalFlashSets} flashcard sets
          </p>
        )}
      </header>

      <section aria-labelledby="library-heading">
        <h2 id="library-heading" className="sr-only">
          Public folders
        </h2>
        {isLoading ? (
          <SkeletonGrid />
        ) : error ? (
          <ErrorState message={error} />
        ) : folders?.length === 0 ? (
          <EmptyState title="No public folders yet" body="Folders that people make public will show up here." />
        ) : (
          <ul className="grid grid-cols-1 gap-5 sm:grid-cols-2 xl:grid-cols-3">
            {folders?.map((folder) => (
              <li key={folder.id}>
                <FolderCard folder={folder} />
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}

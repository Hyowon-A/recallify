import { useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { Plus } from "lucide-react";
import FolderCard from "../components/FolderCard";
import { EmptyState, ErrorState, PageSkeleton } from "../components/PageState";
import { useFolders } from "../api";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { errorMessage, responseError } from "../error";

export default function Dashboard() {
  const queryClient = useQueryClient();
  const foldersQuery = useFolders();
  const folders = foldersQuery.data;
  const error = foldersQuery.error ? errorMessage(foldersQuery.error, "Failed to load folders") : null;
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [folderTitle, setFolderTitle] = useState("");
  const [createError, setCreateError] = useState<string | null>(null);
  const [isCreating, setIsCreating] = useState(false);

  async function handleCreateFolder() {
    const title = folderTitle.trim();
    if (!title) {
      setCreateError("Enter a folder title.");
      return;
    }

    try {
      setIsCreating(true);
      setCreateError(null);

      const res = await fetchWithAuth(`${API_BASE_URL}/folder/create`, {
        method: "POST",
        body: JSON.stringify({
          title,
          isPublic: false,
        }),
      });
      if (!res.ok) throw new Error(await responseError(res));

      setFolderTitle("");
      setIsCreateOpen(false);
      await queryClient.invalidateQueries({ queryKey: ["folders"] });
    } catch (e: unknown) {
      setCreateError(errorMessage(e, "Failed to create folder"));
    } finally {
      setIsCreating(false);
    }
  }

  const totalFolders = folders?.length ?? 0;
  const totalSets = (folders ?? []).reduce(
    (sum, folder) => sum + folder.mcqSetCount + folder.flashSetCount,
    0,
  );

  const openCreate = () => {
    setCreateError(null);
    setIsCreateOpen(true);
  };
  const closeCreate = () => {
    setCreateError(null);
    setIsCreateOpen(false);
  };

  if (foldersQuery.isPending) return <PageSkeleton />;

  return (
    <div className="space-y-6 pb-8">
      <header className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="page-title">
            Dashboard
          </h1>
          {!error && (
            <p className="mt-1 text-sm text-ink-600">
              {totalFolders} {totalFolders === 1 ? "folder" : "folders"} ·{" "}
              {totalSets} {totalSets === 1 ? "set" : "sets"}
            </p>
          )}
        </div>
        {!isCreateOpen && (
          <button
            type="button"
            onClick={openCreate}
            className="btn-primary"
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            New folder
          </button>
        )}
      </header>

      {isCreateOpen && (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            handleCreateFolder();
          }}
          className="surface-card rounded-2xl p-5 sm:p-6"
        >
          <div className="grid gap-4 md:grid-cols-[minmax(0,1fr)_auto] md:items-end">
            <div>
              <label
                htmlFor="folder-title"
                className="text-sm font-semibold text-ink-800"
              >
                Folder title
              </label>
              <div className="field-shell mt-1.5 flex items-center rounded-xl px-4 py-3">
                <input
                  id="folder-title"
                  autoFocus
                  value={folderTitle}
                  onChange={(e) => setFolderTitle(e.target.value)}
                  placeholder="e.g. Data Structures"
                  aria-invalid={createError ? true : undefined}
                  aria-describedby={createError ? "folder-create-error" : undefined}
                  className="w-full bg-transparent outline-none"
                />
              </div>
            </div>

          </div>

          {createError && (
            <p
              id="folder-create-error"
              role="alert"
              className="mt-4 rounded-xl border border-ink-300 bg-ink-100 px-3 py-2 text-sm text-ink-950"
            >
              {createError}
            </p>
          )}

          <div className="mt-5 flex justify-end gap-3">
            <button
              type="button"
              onClick={closeCreate}
              className="btn-ghost"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isCreating}
              className="btn-primary"
            >
              {isCreating ? "Creating..." : "Create folder"}
            </button>
          </div>
        </form>
      )}

      <section aria-labelledby="folders-heading">
        <h2 id="folders-heading" className="sr-only">
          My folders
        </h2>
        {error ? (
          <ErrorState message={error} onRetry={() => foldersQuery.refetch()} />
        ) : folders?.length === 0 ? (
          <EmptyState
            title="No folders yet"
            body="Folders group your MCQ and flashcard sets. Create one to start generating study material."
          >
            {!isCreateOpen && (
              <button type="button" onClick={openCreate} className="btn-outline mt-2">
                <Plus aria-hidden className="h-4 w-4" />
                New folder
              </button>
            )}
          </EmptyState>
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

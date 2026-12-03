import { useState } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, Trash2 } from "lucide-react";
import DeckCard, { type Deck } from "../components/DeckCard";
import SetDeleteModal from "../components/SetDeleteModal";
import CreateModal from "../components/CreateModal";
import SectionHeader from "../components/SectionHeader";
import { EmptyState, ErrorState, PageSkeleton, SkeletonGrid } from "../components/PageState";
import { getJson, useFolders, type Folder as FolderInfo } from "../api";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { errorMessage, responseError } from "../error";

type ApiDeck = Omit<Deck, "id" | "count" | "isPublic"> & {
  id: string | number;
  count?: number;
  isPublic?: boolean;
};

export default function Folder() {
  const nav = useNavigate();
  const queryClient = useQueryClient();
  const { folderPublicId } = useParams<{ folderPublicId: string }>();
  const routeFolder = useLocation().state as FolderInfo | null;

  const [deleteOpen, setDeleteOpen] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);
  const [createType, setCreateType] = useState<"MCQ" | "FLASHCARD" | null>(null);

  // The folder comes from the card that linked here, or from the cached folder list
  // (the "Back to folder" link carries no state).
  const foldersQuery = useFolders();
  const folder =
    (routeFolder?.publicId === folderPublicId ? routeFolder : null) ??
    foldersQuery.data?.find((f) => f.publicId === folderPublicId) ??
    null;

  const setsQuery = useQuery({
    queryKey: ["folderSets", folder?.id],
    queryFn: ({ signal }) => getJson<ApiDeck[]>(`/folder/${folder!.id}/sets`, signal),
    enabled: Boolean(folder?.id),
    select: (all) => {
      const decks: Deck[] = all.map((d) => ({
        ...d,
        id: String(d.id),
        count: Number(d.count ?? 0),
        isPublic: Boolean(d.isPublic),
      }));
      return {
        mcq: decks.filter((d) => d.type === "MCQ"),
        flash: decks.filter((d) => d.type === "FLASHCARD"),
      };
    },
  });

  const folderMissing = !folder && foldersQuery.isSuccess;
  const loadError = foldersQuery.error ?? setsQuery.error;
  const error = folderMissing
    ? "This folder doesn't exist or isn't yours."
    : loadError
      ? errorMessage(loadError, "Failed to load sets")
      : null;

  async function handleDeleteFolder() {
    if (!folder) return;
    setIsDeleting(true);
    setDeleteError(null);
    try {
      const res = await fetchWithAuth(`${API_BASE_URL}/folder/delete/${folder.id}`, { method: "DELETE" });
      if (!res.ok) throw new Error(await responseError(res));
      await queryClient.invalidateQueries({ queryKey: ["folders"] });
      nav("/dashboard");
    } catch (e: unknown) {
      setDeleteOpen(false);
      setDeleteError(errorMessage(e, "Failed to delete folder"));
    } finally {
      setIsDeleting(false);
    }
  }

  const backLink = (
    <Link to="/dashboard" className="back-link">
      <ArrowLeft aria-hidden className="h-4 w-4" />
      Back to folders
    </Link>
  );

  if (!folder || !setsQuery.data) {
    if (error) {
      return (
        <div className="space-y-6 pb-8">
          {backLink}
          <ErrorState message={error} />
        </div>
      );
    }
    return (
      <PageSkeleton>
        <div className="grid items-start gap-6 lg:grid-cols-2">
          <SkeletonGrid count={3} list />
          <SkeletonGrid count={3} list />
        </div>
      </PageSkeleton>
    );
  }

  const { mcq, flash } = setsQuery.data;
  const totalSets = mcq.length + flash.length;
  const totalItems = [...mcq, ...flash].reduce((sum, d) => sum + d.count, 0);

  return (
    <div className="space-y-6 pb-8">
      <header className="space-y-3">
        {backLink}
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h1 className="page-title">{folder.title}</h1>
            <p className="mt-1 text-sm text-ink-600">
              {folder.isPublic ? <span className="font-semibold text-accent-700">Public</span> : "Private"} ·{" "}
              {totalSets} {totalSets === 1 ? "set" : "sets"} · {totalItems} study items
            </p>
          </div>
          <button type="button" onClick={() => setDeleteOpen(true)} disabled={isDeleting} className="btn-outline">
            <Trash2 aria-hidden className="h-4 w-4" />
            Delete folder
          </button>
        </div>
      </header>

      {deleteError && <ErrorState message={deleteError} />}

      <div className="grid items-start gap-6 lg:grid-cols-2">
        <SetList title="MCQ sets" kind="MCQ" sets={mcq} onAdd={() => setCreateType("MCQ")} />
        <SetList title="Flashcard sets" kind="flashcard" sets={flash} onAdd={() => setCreateType("FLASHCARD")} />
      </div>

      {createType && (
        <CreateModal
          key={createType}
          type={createType}
          folder={folder}
          onClose={() => setCreateType(null)}
          onCreated={() => {
            setCreateType(null);
            queryClient.invalidateQueries({ queryKey: ["folderSets", folder.id] });
            queryClient.invalidateQueries({ queryKey: ["folders"] });
          }}
        />
      )}

      <SetDeleteModal
        open={deleteOpen}
        itemName={`folder "${folder.title}"`}
        description="This action cannot be undone. All sets inside this folder may also be permanently removed."
        loading={isDeleting}
        onDelete={handleDeleteFolder}
        onClose={() => {
          if (!isDeleting) setDeleteOpen(false);
        }}
      />
    </div>
  );
}

function SetList({
  title,
  kind,
  sets,
  onAdd,
}: {
  title: string;
  kind: string;
  sets: Deck[];
  onAdd: () => void;
}) {
  return (
    <section className="surface-card rounded-2xl p-6">
      <SectionHeader title={title} onAdd={onAdd} />
      {sets.length === 0 ? (
        <EmptyState title={`No ${kind} sets yet`} body="Generate one from a PDF with New set." />
      ) : (
        <div className="space-y-3">
          {sets.map((d) => (
            <DeckCard key={d.id} deck={d} />
          ))}
        </div>
      )}
    </section>
  );
}

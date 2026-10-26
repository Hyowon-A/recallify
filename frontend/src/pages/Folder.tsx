import { useEffect, useState } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import { ArrowLeft, Trash2 } from "lucide-react";
import DeckCard from "../components/DeckCard";
import SetDeleteModal from "../components/SetDeleteModal";
import CreateModal from "../components/CreateModal";
import SectionHeader from "../components/SectionHeader";
import { EmptyState, ErrorState, SkeletonGrid } from "../components/PageState";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { useTranslation } from "react-i18next";
import { errorMessage, isAbortError } from "../error";

type FolderState = {
  id: string;
  publicId: string;
  title: string;
  isPublic: boolean;
  mcqSetCount: number;
  flashSetCount: number;
};

type ApiFolder = {
  id: string | number;
  publicId: string;
  title: string;
  isPublic: boolean;
  mcqSetCount: number;
  flashSetCount: number;
};

type Deck = {
  id: string;
  title: string;
  count: number;
  isPublic: boolean;
  type: "MCQ" | "FLASHCARD";
  isOwner: boolean;
  newC: number;
  learn: number;
  due: number;
  folderPublicId?: string;
};

type ApiDeck = {
  id: string | number;
  title: string;
  count?: number;
  isPublic?: boolean;
  type: "MCQ" | "FLASHCARD";
  isOwner: boolean;
  newC: number;
  learn: number;
  due: number;
  folderPublicId?: string;
};

export default function Folder() {
  const nav = useNavigate();
  const [mcq, setMcq] = useState<Deck[] | null>(null);
  const [flash, setFlash] = useState<Deck[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [createType, setCreateType] = useState<"MCQ" | "FLASHCARD" | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const { folderPublicId } = useParams<{ folderPublicId: string }>();
  const location = useLocation();
  const routeFolder = (location.state as FolderState | undefined) ?? undefined;
  const [folder, setFolder] = useState<FolderState | null>(routeFolder ?? null);

  const { t } = useTranslation();

  const mapFolder = (f: ApiFolder): FolderState => ({
    id: String(f.id),
    publicId: f.publicId,
    title: f.title,
    isPublic: Boolean(f.isPublic),
    mcqSetCount: Number(f.mcqSetCount ?? 0),
    flashSetCount: Number(f.flashSetCount ?? 0),
  });

  const mapDeck = (d: ApiDeck): Deck => ({
    id: String(d.id),
    title: d.title,
    count: Number(d.count ?? 0),
    isPublic: Boolean(d.isPublic),
    type: d.type,
    isOwner: d.isOwner,
    newC: d.newC,
    learn: d.learn,
    due: d.due,
    folderPublicId: d.folderPublicId,
  });

  useEffect(() => {
    if (routeFolder && routeFolder.publicId === folderPublicId) {
      setFolder(routeFolder);
    }
  }, [routeFolder, folderPublicId]);

  useEffect(() => {
    const ctl = new AbortController();

    async function fetchAll() {
      try {
        setError(null);
        setMcq(null);
        setFlash(null);
        setIsLoading(true);

        let activeFolder = folder;

        if (!activeFolder?.id) {
          const ownFolderRes = await fetchWithAuth(`${API_BASE_URL}/folder/my`, {
            signal: ctl.signal,
          });
          if (!ownFolderRes.ok) throw new Error(await ownFolderRes.text());

          const ownFolders: ApiFolder[] = await ownFolderRes.json();
          let matchedFolder = ownFolders.find(
            (candidate) => candidate.publicId === folderPublicId,
          );

          if (!matchedFolder) {
            const publicFolderRes = await fetchWithAuth(
              `${API_BASE_URL}/folder/public`,
              {
                signal: ctl.signal,
              },
            );
            if (!publicFolderRes.ok) throw new Error(await publicFolderRes.text());

            const publicFolders: ApiFolder[] = await publicFolderRes.json();
            matchedFolder = publicFolders.find(
              (candidate) => candidate.publicId === folderPublicId,
            );
          }

          if (!matchedFolder) {
            throw new Error("Failed to resolve folder.");
          }

          activeFolder = mapFolder(matchedFolder);
          setFolder(activeFolder);
        }

        const res = await fetchWithAuth(
          `${API_BASE_URL}/folder/${activeFolder.id}/sets`,
          {
            signal: ctl.signal,
          },
        );
        if (!res.ok) throw new Error(await res.text());

        const all: ApiDeck[] = await res.json();

        const [mcqs, flashes] = all.reduce<[Deck[], Deck[]]>(
          (acc, d) => {
            const deck = mapDeck(d);
            if (d.type === "MCQ") acc[0].push(deck);
            else if (d.type === "FLASHCARD") acc[1].push(deck);
            return acc;
          },
          [[], []],
        );

        setMcq(mcqs);
        setFlash(flashes);
        setIsLoading(false);
      } catch (e: unknown) {
        if (!isAbortError(e))
          setError(errorMessage(e, "Failed to load decks"));
        setMcq([]);
        setFlash([]);
        setIsLoading(false);
      }
    }

    fetchAll();
    return () => ctl.abort();
  }, [folderPublicId, folder?.id, reloadKey]);

  const activeFolderId = folder?.id;
  const handleAddMCQ = () => setCreateType("MCQ");
  const handleAddFlash = () => setCreateType("FLASHCARD");
  const handleDeleteFolder = async () => {
    if (!activeFolderId) return;

    try {
      setIsDeleting(true);
      setError(null);

      const res = await fetchWithAuth(
        `${API_BASE_URL}/folder/delete/${activeFolderId}`,
        {
          method: "DELETE",
        },
      );
      if (!res.ok) throw new Error(await res.text());

      nav("/dashboard");
    } catch (e: unknown) {
      setError(errorMessage(e, "Failed to delete folder"));
    } finally {
      setIsDeleting(false);
    }
  };
  const totalDecks = (mcq?.length ?? 0) + (flash?.length ?? 0);
  const totalItems = [...(mcq ?? []), ...(flash ?? [])].reduce(
    (sum, deck) => sum + deck.count,
    0,
  );
  const folderName = folder?.title ?? `Folder ${folderPublicId ?? ""}`;
  const visibility = folder?.isPublic ? "Public" : "Private";

  return (
    <div className="space-y-6 pb-8">
      <header className="space-y-3">
        <Link
          to="/dashboard"
          className="inline-flex items-center gap-1.5 rounded-full text-sm font-semibold text-emerald-800 hover:underline focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-600"
        >
          <ArrowLeft aria-hidden className="h-4 w-4" />
          Back to folders
        </Link>
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h1 className="page-title">{folderName}</h1>
            <p className="mt-1 text-sm text-slate-600">
              {visibility} · {totalDecks} {totalDecks === 1 ? "set" : "sets"} · {totalItems} study items
            </p>
          </div>
          <button
            type="button"
            onClick={() => setDeleteOpen(true)}
            disabled={!activeFolderId || isDeleting}
            className="inline-flex cursor-pointer items-center gap-2 rounded-full border border-red-200 bg-white px-4 py-2 text-sm font-semibold text-red-700 transition-colors hover:bg-red-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-red-600 disabled:cursor-not-allowed disabled:opacity-60"
          >
            <Trash2 aria-hidden className="h-4 w-4" />
            Delete folder
          </button>
        </div>
      </header>

      <div className="grid items-start gap-6 lg:grid-cols-2">
        <section className="surface-card rounded-2xl p-6">
          <SectionHeader
            eyebrow="MCQ"
            title={t("sectionHeader.setType.mcq")}
            onAdd={handleAddMCQ}
          />
          {isLoading ? (
            <SkeletonGrid count={3} list />
          ) : error ? (
            <ErrorState message={error} />
          ) : mcq?.length === 0 ? (
            <EmptyState title={t("dashboard.noMcq")} />
          ) : (
            <div className="space-y-3">
              {mcq?.map((d) => (
                <DeckCard key={d.id} deck={d} />
              ))}
            </div>
          )}
        </section>

        <section className="surface-card rounded-2xl p-6">
          <SectionHeader
            eyebrow="Flashcards"
            title={t("sectionHeader.setType.flashcard")}
            onAdd={handleAddFlash}
          />
          {isLoading ? (
            <SkeletonGrid count={3} list />
          ) : flash?.length === 0 ? (
            <EmptyState title={t("dashboard.noFlash")} />
          ) : (
            <div className="space-y-3">
              {flash?.map((d) => (
                <DeckCard key={d.id} deck={d} />
              ))}
            </div>
          )}
        </section>
      </div>

      {createType && folder && (
        <CreateModal
          key={createType}
          type={createType}
          folder={folder}
          onClose={() => setCreateType(null)}
          onCreated={() => {
            setCreateType(null);
            setReloadKey((k) => k + 1);
          }}
        />
      )}

      <SetDeleteModal
        open={deleteOpen}
        itemName={folder?.title ? `folder "${folder.title}"` : "this folder"}
        description="This action cannot be undone. All sets inside this folder may also be permanently removed."
        loading={isDeleting}
        onDelete={handleDeleteFolder}
        onClose={() => {
          if (isDeleting) return;
          setDeleteOpen(false);
        }}
      />
    </div>
  );
}

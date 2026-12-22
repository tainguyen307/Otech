import { useEffect, useState } from "react";
import { LoaderCircle, UserRound } from "lucide-react";
import Avatar from "../components/Avatar";
import PostCard from "../components/PostCard";
import { apiErrorMessage, apiFetch } from "../lib/api";

export default function SearchScreen({
  query = "",
  onOpenProfile,
  onOpenGroup,
}) {
  const [results, setResults] = useState({ users: [], posts: [] });
  const [error, setError] = useState("");
  const [isLoading, setIsLoading] = useState(Boolean(query.trim()));

  useEffect(() => {
    const normalizedQuery = query.trim();
    if (!normalizedQuery) return undefined;

    const controller = new AbortController();
    apiFetch(`/search?q=${encodeURIComponent(normalizedQuery)}`, {
      signal: controller.signal,
    })
      .then(async (response) => {
        if (!response.ok)
          throw new Error(await apiErrorMessage(response, "Search failed."));
        return response.json();
      })
      .then((body) => {
        if (!controller.signal.aborted) {
          setResults({
            users: Array.isArray(body.users) ? body.users : [],
            posts: Array.isArray(body.posts) ? body.posts : [],
          });
        }
      })
      .catch((requestError) => {
        if (!controller.signal.aborted && requestError.name !== "AbortError")
          setError(requestError.message || "Search failed.");
      })
      .finally(() => {
        if (!controller.signal.aborted) setIsLoading(false);
      });

    return () => controller.abort();
  }, [query]);

  const hasQuery = Boolean(query.trim());
  const resultCount = hasQuery
    ? results.users.length + results.posts.length
    : 0;

  return (
    <main className="px-5 pb-28 pt-7 lg:ml-62 lg:px-10 lg:pb-10">
      <div className="mx-auto max-w-245">
        <p className="text-xs font-bold uppercase tracking-[0.18em] text-[#087cf5]">
          Otech discovery
        </p>
        <h1 className="mt-2 text-3xl font-extrabold tracking-[-0.04em] text-[#172238] dark:text-white">
          Search
        </h1>
        <p className="mt-2 text-sm text-[#718097] dark:text-slate-400">
          Results for{" "}
          <strong className="text-[#34445d] dark:text-slate-200">
            {query}
          </strong>
        </p>

        {hasQuery && isLoading && (
          <div className="mt-6 flex items-center justify-center gap-2 rounded-2xl border border-dashed border-[#e3e8f0] p-10 text-sm text-[#718097] dark:border-slate-700 dark:text-slate-400">
            <LoaderCircle size={18} className="animate-spin text-[#087cf5]" />
            Searching people and posts…
          </div>
        )}
        {hasQuery && error && !isLoading && (
          <p
            role="alert"
            className="mt-6 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-700 dark:border-rose-900 dark:bg-rose-950/30 dark:text-rose-300"
          >
            {error}
          </p>
        )}
        {!hasQuery && (
          <p className="mt-6 rounded-2xl border border-dashed border-[#e3e8f0] p-8 text-center text-sm text-[#718097] dark:border-slate-700 dark:text-slate-400">
            Enter a name or phrase in the search bar to find people and posts.
          </p>
        )}
        {hasQuery && !isLoading && !error && resultCount === 0 && (
          <p className="mt-6 rounded-2xl border border-dashed border-[#e3e8f0] p-8 text-center text-sm text-[#718097] dark:border-slate-700 dark:text-slate-400">
            No people or posts matched your search.
          </p>
        )}
        {!isLoading && !error && resultCount > 0 && (
          <div className="mt-7 space-y-8">
            {results.users.length > 0 && (
              <section aria-labelledby="people-results-heading">
                <h2
                  id="people-results-heading"
                  className="mb-3 text-lg font-extrabold text-[#172238] dark:text-white"
                >
                  People
                </h2>
                <div className="grid gap-3 sm:grid-cols-2">
                  {results.users.map((person) => (
                    <button
                      type="button"
                      key={person.id}
                      onClick={() => onOpenProfile(person.id)}
                      className="flex min-w-0 items-center gap-3 rounded-2xl border border-[#e3e8f0] bg-white p-4 text-left transition hover:border-[#087cf5] dark:border-slate-800 dark:bg-slate-900"
                    >
                      <Avatar
                        src={person.avatarUrl}
                        name={person.fullName}
                        className="h-12 w-12 shrink-0"
                      />
                      <span className="min-w-0">
                        <span className="block truncate text-sm font-extrabold text-[#172238] dark:text-white">
                          {person.fullName}
                        </span>
                        <span className="mt-1 block line-clamp-2 text-xs text-[#718097] dark:text-slate-400">
                          {person.bio || "Otech member"}
                        </span>
                      </span>
                      <UserRound
                        size={17}
                        className="ml-auto shrink-0 text-[#087cf5]"
                      />
                    </button>
                  ))}
                </div>
              </section>
            )}
            {results.posts.length > 0 && (
              <section aria-labelledby="post-results-heading">
                <h2
                  id="post-results-heading"
                  className="mb-3 text-lg font-extrabold text-[#172238] dark:text-white"
                >
                  Posts
                </h2>
                <div className="space-y-3">
                  {results.posts.map((post) => (
                    <PostCard
                      key={post.id}
                      post={post}
                      onOpenProfile={onOpenProfile}
                      onOpenGroup={onOpenGroup}
                      readOnly
                      showEngagement={false}
                    />
                  ))}
                </div>
              </section>
            )}
          </div>
        )}
      </div>
    </main>
  );
}

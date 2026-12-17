import { ArrowRight, Moon, Search, Sun, UserRound } from "lucide-react";
import { useState } from "react";
import Logo from "./Logo";
import NotificationCenter from "./NotificationCenter";
import ProfileMenu from "./ProfileMenu";

export default function Header({
  onAuth,
  darkMode,
  onToggleTheme,
  user,
  onSignOut,
  onHome,
  onProfile,
  onOpenNotification,
  activeNav,
  onSearch,
}) {
  const [searchQuery, setSearchQuery] = useState("");

  function submitSearch(event) {
    event.preventDefault();
    const query = searchQuery.trim();
    if (query) onSearch(query);
  }

  return (
    <header className="sticky top-0 z-10 border-b border-[#e3e8f0] bg-white/95 px-5 py-4 backdrop-blur dark:border-slate-800 dark:bg-slate-950/95 lg:ml-62 lg:px-10">
      <div className="mx-auto flex max-w-295 items-center justify-between gap-2 sm:gap-5">
        <div className="lg:hidden">
          <Logo onClick={onHome} />
        </div>
        <form
          onSubmit={submitSearch}
          className="relative flex min-w-0 max-w-110 flex-1"
        >
          <Search
            className="absolute left-4 top-1/2 -translate-y-1/2 text-[#92a0b4]"
            size={18}
          />
          <input
            aria-label="Search Otech"
            maxLength={120}
            value={searchQuery}
            onChange={(event) => setSearchQuery(event.target.value)}
            className="h-11 w-full rounded-xl bg-[#f5f7fa] pl-10 pr-11 text-xs outline-none ring-[#b8d6fb] transition placeholder:text-[#92a0b4] focus:ring-2 sm:pl-11 sm:text-sm dark:bg-slate-900"
            placeholder="Search people or posts"
          />
          <button
            type="submit"
            aria-label="Search"
            disabled={!searchQuery.trim()}
            className="absolute right-1.5 top-1/2 flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-lg text-[#087cf5] transition hover:bg-white disabled:cursor-not-allowed disabled:opacity-40 dark:hover:bg-slate-800"
          >
            <ArrowRight size={17} />
          </button>
        </form>
        <div className="flex items-center gap-2">
          <button
            aria-label={darkMode ? "Use light mode" : "Use dark mode"}
            onClick={onToggleTheme}
            className="rounded-xl p-2.5 text-[#64728a] transition hover:bg-[#f5f7fa] dark:text-slate-300 dark:hover:bg-slate-800"
          >
            {darkMode ? <Sun size={19} /> : <Moon size={19} />}
          </button>
          <NotificationCenter
            key={user?.id || "guest"}
            user={user}
            onAuth={onAuth}
            onSelect={onOpenNotification}
          />
          {user ? (
            <ProfileMenu
              user={user}
              darkMode={darkMode}
              onToggleTheme={onToggleTheme}
              onSignOut={onSignOut}
              onProfile={onProfile}
              onHome={onHome}
              activeNav={activeNav}
            />
          ) : (
            <button
              onClick={onAuth}
              className="hidden h-10 items-center gap-2 rounded-xl bg-[#087cf5] px-4 text-sm font-bold text-white shadow-[0_7px_18px_rgba(8,124,245,0.18)] transition hover:bg-[#006cdf] sm:flex"
            >
              <UserRound size={17} />
              Join Otech
            </button>
          )}
        </div>
      </div>
    </header>
  );
}

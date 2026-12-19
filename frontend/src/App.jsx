import { useCallback, useEffect, useState } from "react";
import Header from "./components/Header";
import { DesktopSidebar, NavButton } from "./components/Navigation";
import { visibleNavItems } from "./components/navigationItems";
import HomeScreen from "./screens/HomeScreen";
import MarketplaceScreen from "./screens/MarketplaceScreen";
import GroupsScreen from "./screens/GroupsScreen";
import MessagesScreen from "./screens/MessagesScreen";
import AuthScreen from "./screens/AuthScreen";
import ProfileScreen from "./screens/ProfileScreen";
import PublicProfileScreen from "./screens/PublicProfileScreen";
import SearchScreen from "./screens/SearchScreen";
import ManagementDashboard from "./screens/ManagementDashboard";
import { useAuth } from "./auth/useAuth.js";
import { hasRole } from "./auth/roles.js";
import { apiErrorMessage, apiFetch } from "./lib/api";

function routeFromLocation() {
  const path = window.location.pathname.replace(/\/+$/, "") || "/";
  const searchParams = new URLSearchParams(window.location.search);
  const categoryId = searchParams.get("categoryId") || "";
  if (path === "/search")
    return {
      activeNav: "Search",
      profileUserId: null,
      conversationId: "",
      searchQuery: searchParams.get("q") || "",
    };
  if (path === "/marketplace")
    return {
      activeNav: "Marketplace",
      profileUserId: null,
      conversationId: "",
      categoryId,
    };
  if (path === "/groups")
    return {
      activeNav: "Groups",
      profileUserId: null,
      conversationId: "",
      groupId: null,
      categoryId,
    };
  const groupMatch = path.match(/^\/groups\/([^/]+)$/);
  if (groupMatch)
    return {
      activeNav: "Groups",
      profileUserId: null,
      conversationId: "",
      groupId: decodeURIComponent(groupMatch[1]),
      categoryId: "",
    };
  if (path === "/messages")
    return { activeNav: "Messages", profileUserId: null, conversationId: "" };
  const conversationMatch = path.match(/^\/messages\/([^/]+)$/);
  if (conversationMatch) {
    return {
      activeNav: "Messages",
      profileUserId: null,
      conversationId: decodeURIComponent(conversationMatch[1]),
    };
  }
  if (path === "/profile")
    return { activeNav: "Profile", profileUserId: null, conversationId: "" };
  const profileMatch = path.match(/^\/profile\/([^/]+)$/);
  if (profileMatch) {
    return {
      activeNav: "Profile",
      profileUserId: decodeURIComponent(profileMatch[1]),
      conversationId: "",
    };
  }
  if (path === "/admin" || path === "/manager")
    return { activeNav: "Management", profileUserId: null, conversationId: "" };
  return { activeNav: "Home", profileUserId: null, conversationId: "" };
}

function App() {
  const [route, setRoute] = useState(routeFromLocation);
  const [saved, setSaved] = useState([]);
  const [authMode, setAuthMode] = useState(null);
  const [actionError, setActionError] = useState("");
  const [darkMode, setDarkMode] = useState(() => {
    const savedTheme = localStorage.getItem("theme");
    return savedTheme
      ? savedTheme === "dark"
      : window.matchMedia("(prefers-color-scheme: dark)").matches;
  });
  const { user, signIn, signOut, updateUser } = useAuth();
  const navigationItems = visibleNavItems(user);
  const {
    activeNav,
    profileUserId,
    conversationId,
    groupId,
    categoryId,
    searchQuery,
  } = route;

  useEffect(() => {
    document.documentElement.classList.toggle("dark", darkMode);
  }, [darkMode]);

  useEffect(() => {
    const handlePopState = () => {
      setRoute(routeFromLocation());
      setActionError("");
    };
    window.addEventListener("popstate", handlePopState);
    return () => window.removeEventListener("popstate", handlePopState);
  }, []);

  const navigateTo = (path) => {
    const targetUrl = new URL(path, window.location.origin);
    const target = `${targetUrl.pathname}${targetUrl.search}${targetUrl.hash}`;
    const current = `${window.location.pathname}${window.location.search}${window.location.hash}`;
    if (current !== target) window.history.pushState({}, "", target);
    setRoute(routeFromLocation());
    setActionError("");
  };
  const requireAuth = useCallback(() => setAuthMode("signIn"), []);
  const handleNavigate = (item) => {
    if (item.requiresAuth && !user) {
      requireAuth();
      return;
    }
    const paths = {
      Home: "/",
      Marketplace: "/marketplace",
      Groups: "/groups",
      Messages: "/messages",
      Profile: "/profile",
      Management: user?.role === "ADMIN" ? "/admin" : "/manager",
    };
    navigateTo(paths[item.label] || "/");
  };
  const handleOpenProfile = (profileId) => {
    navigateTo(
      user?.id === profileId
        ? "/profile"
        : `/profile/${encodeURIComponent(profileId)}`,
    );
  };
  const handleStartConversation = (conversationId) => {
    navigateTo(`/messages/${encodeURIComponent(conversationId)}`);
  };
  const handleOpenNotification = async (notification) => {
    if (notification.referenceId && notification.type === "MESSAGE") {
      navigateTo(`/messages/${encodeURIComponent(notification.referenceId)}`);
    } else if (
      notification.referenceId &&
      notification.type === "FOLLOW_USER"
    ) {
      handleOpenProfile(notification.referenceId);
    } else if (
      notification.referenceId &&
      (notification.type === "GROUP_JOIN_REQUEST" ||
        notification.type === "GROUP_JOIN_ACCEPTED")
    ) {
      navigateTo(`/groups/${encodeURIComponent(notification.referenceId)}`);
    } else if (
      notification.referenceId &&
      (notification.type === "LIKE_POST" ||
        notification.type === "COMMENT_POST")
    ) {
      setActionError("");
      try {
        const response = await apiFetch(
          `/posts/${encodeURIComponent(notification.referenceId)}`,
        );
        if (!response.ok)
          throw new Error(
            await apiErrorMessage(response, "Could not open this post."),
          );
        const post = await response.json();
        const destination = post.groupId
          ? `/groups/${encodeURIComponent(post.groupId)}`
          : "/";
        navigateTo(
          `${destination}#post-${encodeURIComponent(notification.referenceId)}`,
        );
      } catch (requestError) {
        setActionError(requestError.message || "Could not open this post.");
      }
    } else {
      navigateTo("/");
    }
  };
  const handleStartDirectConversation = async (recipientId) => {
    if (!user) {
      requireAuth();
      return;
    }
    setActionError("");
    try {
      const response = await apiFetch("/conversations", {
        method: "POST",
        body: JSON.stringify({ recipientId }),
      });
      if (!response.ok)
        throw new Error(
          await apiErrorMessage(response, "Could not start this conversation."),
        );
      const conversation = await response.json();
      handleStartConversation(conversation.id);
    } catch (requestError) {
      setActionError(
        requestError.message || "Could not start this conversation.",
      );
    }
  };
  return (
    <div className="min-h-screen bg-background text-foreground">
      <DesktopSidebar
        activeNav={activeNav}
        onNavigate={handleNavigate}
        onAuth={requireAuth}
        items={navigationItems}
        user={user}
      />
      <Header
        activeNav={activeNav}
        onAuth={requireAuth}
        darkMode={darkMode}
        onOpenNotification={handleOpenNotification}
        onToggleTheme={() =>
          setDarkMode((value) => {
            const next = !value;
            localStorage.setItem("theme", next ? "dark" : "light");
            return next;
          })
        }
        user={user}
        onSignOut={() => {
          signOut();
          navigateTo("/");
        }}
        onHome={() => navigateTo("/")}
        onProfile={() => navigateTo("/profile")}
        onSearch={(query) =>
          navigateTo(`/search?q=${encodeURIComponent(query)}`)
        }
      />
      {actionError && (
        <div
          role="alert"
          className="mx-5 mt-4 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700 lg:ml-67 lg:mr-10 dark:border-rose-900 dark:bg-rose-950/30 dark:text-rose-300"
        >
          {actionError}
        </div>
      )}
      {activeNav === "Home" && (
        <HomeScreen
          saved={saved}
          onSave={(id) =>
            setSaved((current) =>
              current.includes(id)
                ? current.filter((item) => item !== id)
                : [...current, id],
            )
          }
          onAuth={requireAuth}
          onOpenProfile={handleOpenProfile}
          onOpenGroup={(id) => navigateTo(`/groups/${encodeURIComponent(id)}`)}
          onMessage={handleStartDirectConversation}
          onBrowseCategory={(id) =>
            navigateTo(`/marketplace?categoryId=${encodeURIComponent(id)}`)
          }
          onBrowseGroupCategory={(id) =>
            navigateTo(`/groups?categoryId=${encodeURIComponent(id)}`)
          }
          onBrowseMarket={() => navigateTo("/marketplace")}
          onBrowseGroups={() => navigateTo("/groups")}
          user={user}
        />
      )}
      {activeNav === "Search" && (
        <SearchScreen
          key={searchQuery}
          query={searchQuery}
          onOpenProfile={handleOpenProfile}
          onOpenGroup={(id) => navigateTo(`/groups/${encodeURIComponent(id)}`)}
          user={user}
        />
      )}
      {activeNav === "Marketplace" && (
        <MarketplaceScreen
          key={categoryId}
          initialCategoryId={categoryId}
          user={user}
          onAuth={requireAuth}
          onOpenProfile={handleOpenProfile}
          onStartConversation={handleStartConversation}
          onOpenMessages={(id) =>
            navigateTo(id ? `/messages/${encodeURIComponent(id)}` : "/messages")
          }
        />
      )}
      {activeNav === "Groups" && (
        <GroupsScreen
          key={categoryId}
          groupId={groupId}
          initialCategoryId={categoryId}
          onOpenGroup={(id) => navigateTo(`/groups/${encodeURIComponent(id)}`)}
          onBack={() => navigateTo("/groups")}
          user={user}
          onAuth={requireAuth}
          onOpenProfile={handleOpenProfile}
          onMessage={handleStartDirectConversation}
          saved={saved}
          onSave={(id) =>
            setSaved((current) =>
              current.includes(id)
                ? current.filter((item) => item !== id)
                : [...current, id],
            )
          }
        />
      )}
      {activeNav === "Messages" && user && (
        <MessagesScreen
          key={conversationId || "messages"}
          user={user}
          onOpenProfile={handleOpenProfile}
          initialConversationId={conversationId}
          onAuth={requireAuth}
        />
      )}
      {activeNav === "Messages" && !user && (
        <main className="px-5 py-16 text-center lg:ml-62">
          <h1 className="text-2xl font-extrabold">Sign in to view messages</h1>
          <button
            onClick={requireAuth}
            className="mt-4 rounded-xl bg-[#087cf5] px-4 py-3 text-sm font-bold text-white"
          >
            Sign in
          </button>
        </main>
      )}
      {activeNav === "Profile" && profileUserId && (
        <PublicProfileScreen
          key={profileUserId}
          userId={profileUserId}
          currentUser={user}
          onBack={() => navigateTo("/")}
          onAuth={requireAuth}
          onMessage={handleStartDirectConversation}
          onOpenProfile={handleOpenProfile}
          onOpenGroup={(id) => navigateTo(`/groups/${encodeURIComponent(id)}`)}
        />
      )}
      {activeNav === "Profile" && !profileUserId && user && (
        <ProfileScreen
          user={user}
          onUpdateUser={updateUser}
          onSignOut={() => {
            signOut();
            navigateTo("/");
          }}
        />
      )}
      {activeNav === "Profile" && !profileUserId && !user && (
        <main className="px-5 py-16 text-center lg:ml-62">
          <h1 className="text-2xl font-extrabold">
            Sign in to view your profile
          </h1>
          <button
            onClick={requireAuth}
            className="mt-4 rounded-xl bg-[#087cf5] px-4 py-3 text-sm font-bold text-white"
          >
            Sign in
          </button>
        </main>
      )}
      {activeNav === "Management" && hasRole(user, "MANAGER", "ADMIN") && (
        <ManagementDashboard user={user} />
      )}
      {activeNav === "Management" && !hasRole(user, "MANAGER", "ADMIN") && (
        <main className="px-5 py-16 text-center lg:ml-62">
          <h1 className="text-2xl font-extrabold">
            Management access required
          </h1>
          <p className="mt-2 text-sm text-slate-500">
            Sign in with a manager or admin account to continue.
          </p>
          {!user && (
            <button
              onClick={requireAuth}
              className="mt-4 rounded-xl bg-[#087cf5] px-4 py-3 text-sm font-bold text-white"
            >
              Sign in
            </button>
          )}
        </main>
      )}
      <nav className="fixed inset-x-0 bottom-0 z-20 flex justify-around gap-1 border-t border-border bg-surface px-2 py-3 lg:hidden">
        {navigationItems.map((item) => (
          <NavButton
            key={item.label}
            item={item}
            active={activeNav === item.label}
            onClick={() => handleNavigate(item)}
            mobile
          />
        ))}
      </nav>
      {authMode && (
        <AuthScreen
          initialMode={authMode}
          onClose={() => setAuthMode(null)}
          onSignedIn={(response) => {
            signIn(response);
            setAuthMode(null);
          }}
        />
      )}
    </div>
  );
}

export default App;

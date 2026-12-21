export const modOrigin = "https://genericskyblockmod.com";
export const botOrigin = "https://bot.genericskyblockmod.com";
export const modHosts = ["genericskyblockmod.com", "client.genericskyblockmod.com"];
export const botHosts = ["bot.genericskyblockmod.com", "bot.localhost"];
export const discordInvite = "https://discord.gg/EnRekTRk8B";
export const botRepository = "https://github.com/Generic-Skyblock-Inc/generic-skyblock-bot";

function splitHost(host: string | null) {
  const [hostname, port] = (host ?? "").toLowerCase().split(":", 2);
  return { hostname, port: port ? `:${port}` : "" };
}

export function siteLinks(host: string | null) {
  const { hostname, port } = splitHost(host);

  if (hostname === "localhost" || hostname === "bot.localhost") {
    return { modHome: `http://localhost${port}`, botHome: `http://bot.localhost${port}` };
  }

  if (hostname === "127.0.0.1") {
    return { modHome: `http://127.0.0.1${port}`, botHome: "/bot" };
  }

  return { modHome: modOrigin, botHome: botOrigin };
}

export function botPaths(host: string | null) {
  const { hostname } = splitHost(host);
  const prefix = botHosts.includes(hostname) ? "" : "/bot";

  return {
    home: prefix || "/",
    terms: `${prefix}/terms`,
    privacy: `${prefix}/privacy`,
  };
}

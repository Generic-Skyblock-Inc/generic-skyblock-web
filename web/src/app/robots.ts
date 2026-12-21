import type { MetadataRoute } from "next";
import { modOrigin } from "@/lib/site";

export default function robots(): MetadataRoute.Robots {
  return {
    rules: { userAgent: "*", allow: "/" },
    sitemap: `${modOrigin}/sitemap.xml`,
  };
}

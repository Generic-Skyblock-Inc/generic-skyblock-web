import type { MetadataRoute } from "next";
import { featurePageList, featurePath } from "@/lib/featurePages";
import { botOrigin, modOrigin } from "@/lib/site";

export default function sitemap(): MetadataRoute.Sitemap {
  return [
    { url: `${modOrigin}/` },
    { url: `${modOrigin}/features` },
    ...featurePageList.map((page) => ({ url: modOrigin + featurePath(page) })),
    { url: `${modOrigin}/import` },
    { url: `${modOrigin}/faq` },
    { url: `${modOrigin}/releases` },
    { url: `${botOrigin}/` },
  ];
}

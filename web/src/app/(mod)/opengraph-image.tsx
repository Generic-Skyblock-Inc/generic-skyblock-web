import { ImageResponse } from "next/og";

export const alt = "Generic Skyblock Mod, a Fabric mod for Hypixel SkyBlock";
export const size = { width: 1200, height: 630 };
export const contentType = "image/png";

export default function OpenGraphImage() {
  return new ImageResponse(
    (
      <div
        style={{
          width: "100%",
          height: "100%",
          display: "flex",
          flexDirection: "column",
          justifyContent: "center",
          padding: 96,
          background: "#0f1012",
          color: "#ecedef",
        }}
      >
        <div style={{ fontSize: 80 }}>Generic Skyblock Mod</div>
        <div style={{ marginTop: 20, fontSize: 40, color: "#b3b7be" }}>
          Open-source Fabric mod for Hypixel SkyBlock
        </div>
        <div style={{ marginTop: 44, fontSize: 32, color: "#649ef9" }}>Minecraft 26.2 and 26.3</div>
      </div>
    ),
    size,
  );
}

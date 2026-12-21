import CommandTable from "@/components/CommandTable";
import FeatureArticle from "@/components/FeatureArticle";
import FeatureTable from "@/components/FeatureTable";
import { featureMetadata, featurePages } from "@/lib/featurePages";

export const metadata = featureMetadata(featurePages.itemList);

export default function ItemListPage() {
  return (
    <FeatureArticle page={featurePages.itemList} heading="Item list, recipes and storage" related={[featurePages.profileViewer, featurePages.hud]}>
      <p>NEU-style item list on 26.2 and 26.3, using NEU repo data. Covers crafting, forge, NPC shops, trades, Kat upgrades, mob drops, stars and reforges, with a craft tree and Craft Helper for missing materials.</p>

      <h2>Keys</h2>
      <CommandTable
        label="Key"
        rows={[
          ["R", "Recipes"],
          ["U", "Usages"],
          ["F", "Favorite"],
          ["O", "Toggle the item list"],
          ["F1", "Wiki page"],
          ["Ctrl + F", "Search the open container"],
          ["L", "Lock slot"],
          ["V", "Protect item"],
        ]}
      />

      <h2>Search syntax</h2>
      <CommandTable
        label="Query"
        rows={[
          ["@legendary", "Rarity"],
          ["#ferocity", "Lore"],
          ["stat:", "Stat"],
          ["type:", "Item type"],
          ["!word", "Exclude"],
          ["sword | bow", "Either"],
          ["\"exact phrase\"", "Phrase"],
        ]}
      />
      <p>Sorts by name, rarity, lowest BIN or 7 day average. The same syntax works in container search, which also does math.</p>

      <h2>Storage and wardrobe</h2>
      <FeatureTable
        rows={[
          { name: "Storage Overlay", text: "Ender Chest and backpacks on one scrolling, searchable screen. Each page has to be opened once, then it's cached per profile.", on: false },
          { name: "Custom Wardrobe", text: "Wardrobe sets as cards.", on: false },
          { name: "Wardrobe Keybinds", text: "1-9, 0, - and = to equip, arrows to change page. Works for armor, equipment and loadouts.", on: true },
          { name: "Pet Wheel", text: "Up to 8 favorites on G. Opens /pets and highlights your pick.", on: false },
          { name: "Inventory Buttons", text: "Command buttons you place around menus with an editor.", on: false },
        ]}
      />

      <h2>Slot and item protection</h2>
      <FeatureTable
        rows={[
          { name: "Slot Lock", text: "Blocks drops, swaps and clicks on locked slots, and selling or salvaging a matching item.", on: true },
          { name: "Item Protection", text: "Blocks drop, sell, salvage, trade and auction for that item anywhere. Optional rules for starred, recombobulated or items over a set value.", on: true },
          { name: "Slot Binding", text: "Shift click swaps bound slots with the hotbar.", on: false },
        ]}
      />
    </FeatureArticle>
  );
}

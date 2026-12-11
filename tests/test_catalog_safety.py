"""Host regression: Android source wiring and the exact repair SQL on SQLite."""
import re
import sqlite3
import unittest
from pathlib import Path

PROJECT = Path(__file__).resolve().parents[1]
APP = PROJECT / "app/src/main/java/com/example"
BOOK = "https://calendly.com/oceantidedrop/ai-surfer-business-ai-consultation"
HOME = "https://aisurfer.surf"
OLD_BOOK = "https://calendly.com/oceantidedrop/new-meeting"
OLD_WEB = "https://aisurferotd.pages.dev"

def src(name):
    return (APP / name).read_text()

class CatalogSafety(unittest.TestCase):
    def test_products_screen_does_not_offer_a_destructive_sync(self):
        self.assertNotIn("Sync Catalog", src("ui/screens/ProductsScreen.kt"))
        self.assertNotIn("forceSyncOfficialProducts", src("ui/OceanSurferViewModel.kt"))
        self.assertNotIn("DELETE FROM business_faq", src("data/local/AppDao.kt"))
        self.assertNotIn("DELETE FROM products\"", src("data/local/AppDao.kt"))

    def test_startup_does_not_clear_an_existing_catalog(self):
        db = src("data/local/AppDatabase.kt")
        self.assertNotIn("deleteAll", db)
        self.assertNotIn("fallbackToDestructiveMigration", db)
        self.assertIn("if (productDao.getCount() == 0)", db)
        self.assertIn("if (faqDao.getCount() == 0)", db)
        self.assertIn("withTransaction", db)

    def test_android_actions_share_current_links(self):
        links = APP / "CatalogLinks.kt"
        self.assertTrue(links.exists(), "Android links are not centralized")
        constants = links.read_text()
        self.assertIn(f'const val WEBSITE = "{HOME}"', constants)
        self.assertIn(f'const val CONSULTATION = "{BOOK}"', constants)
        for name in ("ui/screens/ClientHubScreen.kt", "ai/SurferAiReceptionist.kt", "data/local/AppDatabase.kt"):
            contents = src(name)
            self.assertIn("CatalogLinks.CONSULTATION", contents)
            self.assertNotIn(OLD_BOOK, contents)
        self.assertIn("CatalogLinks.WEBSITE", src("ui/screens/ProductsScreen.kt"))

    def test_sql_repairs_only_exact_stock_matches_and_is_idempotent(self):
        target = APP / "data/local/CatalogLinkRepair.kt"
        self.assertTrue(target.exists(), "No targeted stock-only repair exists")
        source = target.read_text()
        sql = dict(re.findall(r'(PRODUCT_UPDATE|FAQ_UPDATE) = "([^"]+)"', source))
        self.assertEqual(set(sql), {"PRODUCT_UPDATE", "FAQ_UPDATE"})
        db = sqlite3.connect(":memory:")
        db.executescript("""
          CREATE TABLE products (id INTEGER PRIMARY KEY, slug TEXT, name TEXT, directUrl TEXT, price REAL);
          CREATE TABLE business_faq (id INTEGER PRIMARY KEY, question TEXT, answer TEXT);
          CREATE TABLE calls (id INTEGER PRIMARY KEY, note TEXT);
        """)
        db.executemany("INSERT INTO products VALUES (?, ?, ?, ?, ?)", [
            (11, "wave-builder", "Wave Builder", OLD_BOOK, 1997),
            (12, "big-kahuna", "Big Kahuna", "https://example.com/my-calendar", 3997),
            (101, "wave-builder", "Custom consult", OLD_BOOK, 25),
            (1, "wave-check", "Custom survey", OLD_WEB + "/wave-check", 10),
        ])
        db.executemany("INSERT INTO business_faq VALUES (?, ?, ?)", [
            (5, "Book a call?", "Use " + OLD_BOOK),
            (8, "Team schedule?", "Use " + OLD_BOOK),
            (1, "About us?", "My custom copy: " + OLD_WEB),
        ])
        db.execute("INSERT INTO calls VALUES (1, 'retained call')")
        for _ in range(2):
            db.execute(sql["PRODUCT_UPDATE"], (BOOK, 11, "wave-builder", "Wave Builder", OLD_BOOK))
            db.execute(sql["PRODUCT_UPDATE"], (BOOK, 12, "big-kahuna", "Big Kahuna", OLD_BOOK))
            db.execute(sql["PRODUCT_UPDATE"], (HOME + "/wave-check", 1, "wave-check", "Wave Check", OLD_WEB + "/wave-check"))
            db.execute(sql["FAQ_UPDATE"], ("Use " + BOOK, 5, "Book a call?", "Use " + OLD_BOOK))
            db.execute(sql["FAQ_UPDATE"], ("Official copy at " + HOME, 1, "About us?", "Official copy at " + OLD_WEB))
        self.assertEqual(list(db.execute("SELECT id,directUrl,price FROM products ORDER BY id")), [
            (1, OLD_WEB + "/wave-check", 10), (11, BOOK, 1997),
            (12, "https://example.com/my-calendar", 3997), (101, OLD_BOOK, 25),
        ])
        self.assertEqual(list(db.execute("SELECT id,answer FROM business_faq ORDER BY id")), [
            (1, "My custom copy: " + OLD_WEB), (5, "Use " + BOOK), (8, "Use " + OLD_BOOK),
        ])
        self.assertEqual(db.execute("SELECT note FROM calls").fetchone(), ("retained call",))

if __name__ == "__main__":
    unittest.main()

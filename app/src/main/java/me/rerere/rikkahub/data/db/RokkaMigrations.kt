package me.rerere.rikkahub.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.rikkahub.data.db.migrations.Migration_34_35

/**
 * Rokka: upstream's migrations, re-labelled to run after the fork's own schema step.
 *
 * Upstream's files in `data.db.migrations` stay byte-identical to upstream, version numbers
 * included, so fixes there merge without conflicts. The fork's own schema steps come first in the
 * chain: the first one (`shell_command_whitelist`, 3.3.4-4) took 34 -> 35, the number upstream's
 * next step uses, so every upstream step from 34 on runs one later here. Upstream's `Migration_34_35`
 * (3.4.0, conversation `preview`) is 35 -> 36, and the next upstream step continues from there.
 *
 * Upstream's own object must never be registered, neither here nor in `AppDatabaseFactory`: its
 * slot 34 -> 35 is already the fork's `AutoMigration`, and Room only logs "Overriding migration" when
 * two migrations claim a slot.
 *
 * The entries delegate, so upstream's SQL runs on a schema that also has the fork's columns, and the
 * `DatabaseMigrationTracker` state they report carries upstream's numbers (nothing displays them).
 * `RokkaMigrationsTest` runs each entry on a real database after every merge.
 *
 * Procedure for the next upstream bump: CUSTOMIZATIONS.md, "Merging an upstream database bump".
 */
internal object RokkaMigrations {
    /** Upstream's `Migration_34_35`, run as 35 -> 36. */
    private val upstream_34_35 = object : Migration(35, 36) {
        override fun migrate(db: SupportSQLiteDatabase) = Migration_34_35.migrate(db)
    }

    /** Every step after the fork's own 34 -> 35, oldest first. [AppDatabaseFactory] registers them first. */
    val ALL: Array<Migration> = arrayOf(upstream_34_35)
}

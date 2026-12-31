package com.hesab.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.BankMessageDoubt

class HesabConverters {
  @TypeConverter
  fun fromTransactionType(type: TransactionType): String = type.name

  @TypeConverter
  fun toTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

  @TypeConverter
  fun fromDoubts(doubts: Set<BankMessageDoubt>): String = doubts.joinToString(",") { it.name }

  @TypeConverter
  fun toDoubts(value: String): Set<BankMessageDoubt> {
    val names = value.split(",")
    return BankMessageDoubt.entries.filter { it.name in names }.toSet()
  }
}

@Database(
  entities =
    [
      CategoryEntity::class,
      TransactionEntity::class,
      LoanEntity::class,
      LoanInstallmentEntity::class,
      UncertainMessageEntity::class,
    ],
  version = 8,
  exportSchema = false,
)
@TypeConverters(HesabConverters::class)
abstract class HesabDatabase : RoomDatabase() {
  abstract fun hesabDao(): HesabDao

  companion object {
    @Volatile private var instance: HesabDatabase? = null

    private val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE transactions ADD COLUMN smsHash TEXT")
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_transactions_smsHash ON transactions(smsHash)"
          )
        }
      }

    private val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE transactions ADD COLUMN bankName TEXT")
        }
      }

    private val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE transactions ADD COLUMN smsSender TEXT")
        }
      }

    private val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `loans` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `title` TEXT NOT NULL,
              `monthlyAmountRial` INTEGER NOT NULL,
              `startEpochDay` INTEGER NOT NULL,
              `endEpochDay` INTEGER NOT NULL,
              `categoryId` INTEGER NOT NULL,
              `bankName` TEXT,
              `note` TEXT NOT NULL,
              `createdAtMillis` INTEGER NOT NULL,
              FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
            )
            """
              .trimIndent()
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_loans_categoryId` ON `loans` (`categoryId`)")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `loan_installments` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `loanId` INTEGER NOT NULL,
              `installmentNumber` INTEGER NOT NULL,
              `jalaliYear` INTEGER NOT NULL,
              `jalaliMonth` INTEGER NOT NULL,
              `dueEpochDay` INTEGER NOT NULL,
              `amountRial` INTEGER NOT NULL,
              `isPaid` INTEGER NOT NULL,
              `paidAtMillis` INTEGER,
              `linkedTransactionId` INTEGER,
              FOREIGN KEY(`loanId`) REFERENCES `loans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
              FOREIGN KEY(`linkedTransactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
            )
            """
              .trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_loan_installments_loanId` ON `loan_installments` (`loanId`)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_loan_installments_linkedTransactionId` ON `loan_installments` (`linkedTransactionId`)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_loan_installments_dueEpochDay` ON `loan_installments` (`dueEpochDay`)"
          )
        }
      }

    private val MIGRATION_5_6 =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE `categories` ADD COLUMN `excludeFromTotals` INTEGER NOT NULL DEFAULT 0"
          )
          val name = DefaultCategories.LIQUIDITY_CATEGORY_NAME
          db.execSQL(
            "UPDATE `categories` SET `excludeFromTotals` = 1 WHERE `name` = ?",
            arrayOf(name),
          )
          db.execSQL(
            """
            INSERT INTO `categories` (`name`, `type`, `iconKey`, `colorHex`, `isDefault`, `excludeFromTotals`)
            SELECT ?, 'EXPENSE', 'swap_horiz', 4281381063, 1, 1
            WHERE NOT EXISTS (SELECT 1 FROM `categories` WHERE `name` = ? AND `type` = 'EXPENSE')
            """
              .trimIndent(),
            arrayOf(name, name),
          )
          db.execSQL(
            """
            INSERT INTO `categories` (`name`, `type`, `iconKey`, `colorHex`, `isDefault`, `excludeFromTotals`)
            SELECT ?, 'INCOME', 'swap_horiz', 4281381063, 1, 1
            WHERE NOT EXISTS (SELECT 1 FROM `categories` WHERE `name` = ? AND `type` = 'INCOME')
            """
              .trimIndent(),
            arrayOf(name, name),
          )
        }
      }

    private val MIGRATION_6_7 =
      object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE `transactions` ADD COLUMN `excludeFromTotals` INTEGER")
        }
      }

    private val MIGRATION_7_8 =
      object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `uncertain_messages` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `sender` TEXT NOT NULL,
              `body` TEXT NOT NULL,
              `receivedAtMillis` INTEGER NOT NULL,
              `amountRial` INTEGER NOT NULL,
              `type` TEXT NOT NULL,
              `doubts` TEXT NOT NULL,
              `messageKey` TEXT NOT NULL,
              `status` TEXT NOT NULL,
              `transactionId` INTEGER
            )
            """
              .trimIndent()
          )
        }
      }

    fun getInstance(context: Context): HesabDatabase =
      instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                HesabDatabase::class.java,
                "hesab.db",
              )
              .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
              )
              .build()
              .also { instance = it }
        }
  }
}

object DefaultCategories {
  const val LIQUIDITY_CATEGORY_NAME = "مدیریت نقدینگی"

  val items: List<CategoryEntity> =
    listOf(
      CategoryEntity(
        name = "خوراک و رستوران",
        type = TransactionType.EXPENSE,
        iconKey = "restaurant",
        colorHex = 0xFFFF9500L,
        isDefault = true,
      ),
      CategoryEntity(
        name = "حمل‌ونقل",
        type = TransactionType.EXPENSE,
        iconKey = "directions_car",
        colorHex = 0xFF007AFFL,
        isDefault = true,
      ),
      CategoryEntity(
        name = "خرید",
        type = TransactionType.EXPENSE,
        iconKey = "shopping_bag",
        colorHex = 0xFFFF2D55L,
        isDefault = true,
      ),
      CategoryEntity(
        name = "قبوض و خانه",
        type = TransactionType.EXPENSE,
        iconKey = "home",
        colorHex = 0xFF30B0C7L,
        isDefault = true,
      ),
      CategoryEntity(
        name = "اینترنت و موبایل",
        type = TransactionType.EXPENSE,
        iconKey = "wifi",
        colorHex = 0xFF32ADE6L,
        isDefault = true,
      ),
      CategoryEntity(
        name = "هوش مصنوعی و اشتراک‌ها",
        type = TransactionType.EXPENSE,
        iconKey = "auto_awesome",
        colorHex = 0xFF5856D6L,
        isDefault = true,
      ),
      CategoryEntity(
        name = "سلامت",
        type = TransactionType.EXPENSE,
        iconKey = "local_hospital",
        colorHex = 0xFFFF3B30L,
        isDefault = true,
      ),
      CategoryEntity(
        name = "تفریح",
        type = TransactionType.EXPENSE,
        iconKey = "movie",
        colorHex = 0xFFAF52DEL,
        isDefault = true,
      ),
      CategoryEntity(
        name = "سایر هزینه‌ها",
        type = TransactionType.EXPENSE,
        iconKey = "more_horiz",
        colorHex = 0xFF8E8E93L,
        isDefault = true,
      ),
      CategoryEntity(
        name = LIQUIDITY_CATEGORY_NAME,
        type = TransactionType.EXPENSE,
        iconKey = "swap_horiz",
        colorHex = 0xFF30B0C7L,
        isDefault = true,
        excludeFromTotals = true,
      ),
      CategoryEntity(
        name = "حقوق",
        type = TransactionType.INCOME,
        iconKey = "work",
        colorHex = 0xFF34C759L,
        isDefault = true,
      ),
      CategoryEntity(
        name = "فریلنس و پروژه",
        type = TransactionType.INCOME,
        iconKey = "laptop",
        colorHex = 0xFF5856D6L,
        isDefault = true,
      ),
      CategoryEntity(
        name = "هدیه و متفرقه",
        type = TransactionType.INCOME,
        iconKey = "card_giftcard",
        colorHex = 0xFFFF9500L,
        isDefault = true,
      ),
      CategoryEntity(
        name = LIQUIDITY_CATEGORY_NAME,
        type = TransactionType.INCOME,
        iconKey = "swap_horiz",
        colorHex = 0xFF30B0C7L,
        isDefault = true,
        excludeFromTotals = true,
      ),
    )
}

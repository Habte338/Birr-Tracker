package com.example.domain.parser

data class SmsFixtureSample(
  val id: String,
  val label: String,
  val senderAddress: String,
  val rawBody: String,
  val receivedAtMillis: Long,
)

object SmsFixturesCatalog {

  val realFixtures: List<SmsFixtureSample> =
    listOf(
      SmsFixtureSample(
        id = "telebirr_received",
        label = "Telebirr In",
        senderAddress = "127",
        rawBody =
          "Dear Abebe, You have received ETB 2,500.00 from Dawit Kebede (251911223344) on 15/03/2025 14:22:10. Your transaction number is CB84X91KL0. Your current E-Money Account balance is ETB 9,314.17.To download your payment information please click https://transactioninfo.ethiotelecom.et/receipt/CB84X91KL0",
        receivedAtMillis = 1_742_037_730_000L,
      ),
      SmsFixtureSample(
        id = "telebirr_transferred",
        label = "Telebirr Out + Fee",
        senderAddress = "127",
        rawBody =
          "Dear Abebe, You have transferred ETB 1,000.00 to Tigist Haile (251922334455) on 16/03/2025 09:15:30. The service fee is ETB 5.00 and 15% VAT on the service fee is ETB 0.75. Your transaction number is CB91M02PQ1. Your current balance is ETB 8,308.42. https://transactioninfo.ethiotelecom.et/receipt/CB91M02PQ1",
        receivedAtMillis = 1_742_105_730_000L,
      ),
      SmsFixtureSample(
        id = "telebirr_package",
        label = "Telebirr Package",
        senderAddress = "telebirr",
        rawBody =
          "Dear Abebe, You have paid ETB 100.00 for package Monthly Voice & Data 2GB purchase made for 251933445566 on 17/03/2025 11:05:44. Your transaction number is CD12N45RT9. Your telebirr account balance is ETB 8,208.42.",
        receivedAtMillis = 1_742_198_744_000L,
      ),
      SmsFixtureSample(
        id = "telebirr_bill",
        label = "Telebirr Bill",
        senderAddress = "127",
        rawBody =
          "Dear Abebe, You have paid ETB 850.00 to Ethiopian Electric Utility & Authority , Bill reference number EEU-882910 on 18/03/2025 16:40:00. The service fee is ETB 0.00 and 15% VAT on the service fee is ETB 0.00. Your transaction number is CE77P11XY2. Your current E-Money Account balance is ETB 7,358.42.",
        receivedAtMillis = 1_742_305_200_000L,
      ),
      SmsFixtureSample(
        id = "boa_credit_telebirr",
        label = "BOA Telebirr Transfer",
        senderAddress = "BOA",
        rawBody =
          "Dear Abebe, your account 1*****03 was credited with ETB 3,000.00 by A/r Tele Birr. Available Balance: ETB 14,250.00. Receipt: https://cs.bankofabyssinia.com/slip/?trx=FT25077ABCD1",
        receivedAtMillis = 1_742_370_000_000L,
      ),
      SmsFixtureSample(
        id = "boa_debit_no_counterparty",
        label = "BOA Debit",
        senderAddress = "BOA",
        rawBody =
          "Dear Abebe, your account 1*****03 was debited with ETB 450.00. Available Balance: ETB 13,800.00. Receipt: https://cs.bankofabyssinia.com/slip/?trx=FT25078EFGH2",
        receivedAtMillis = 1_742_380_000_000L,
      ),
      SmsFixtureSample(
        id = "cbe_transfer_out",
        label = "CBE Out + Charges",
        senderAddress = "CBE",
        rawBody =
          "Dear Abebe, You have transferred ETB 1,000.00 from account 1********5761 to account 1********5687 (Kebede Alemu) on 19-Mar-2025. Service charge of ETB 0.50, VAT(15%) of ETB 0.08 and Disaster Recovery(5%) of ETB 0.03, with total of ETB 1,000.61. Your current balance is ETB 1,192.28. Thank you for Banking with CBE! https://mbreciept.cbe.com.et/v2-hfHCxO8Bx1QgMUhiUlnd",
        receivedAtMillis = 1_742_390_000_000L,
      ),
      SmsFixtureSample(
        id = "cbe_received",
        label = "CBE Received",
        senderAddress = "CBE",
        rawBody =
          "Dear Abebe, You have received ETB 14,250.00 from account 1********9012 (Selamawit Tadesse) to your account 1********5761. Your current balance is ETB 15,442.28. Thank you for Banking with CBE! https://mbreciept.cbe.com.et/v2-jkL99MpQx2ZaBcDeFgHi",
        receivedAtMillis = 1_742_400_000_000L,
      ),
    )
}

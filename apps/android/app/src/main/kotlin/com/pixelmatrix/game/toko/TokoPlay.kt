package com.pixelmatrix.game.toko

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

/** Isi satu daftar pembelian dari Google, sudah dipilah. */
class IsiBelanja(val lunas: Set<Produk>, val tertunda: Set<Produk>, val belumDiakui: List<Purchase>)

fun pilah(daftar: List<Purchase>): IsiBelanja {
    val lunas = LinkedHashSet<Produk>()
    val tertunda = LinkedHashSet<Produk>()
    val belum = ArrayList<Purchase>()
    for (p in daftar) {
        val barang = p.productsList.mapNotNull { Produk.dari(it.productId) }
        when (p.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                lunas += barang
                if (!p.isAcknowledged) belum += p
            }
            Purchase.PurchaseState.PENDING -> tertunda += barang
        }
    }
    return IsiBelanja(lunas, tertunda - lunas, belum)
}

/** Toko sungguhan lewat Google Play Billing. */
class TokoPlay(context: Context) : Toko(context), PurchasesUpdatedListener {
    private val utama = Handler(Looper.getMainLooper())
    private val rincian = HashMap<Produk, ProductDetails>()
    private var menyambung = false
    private val klien = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    /** Jawaban Google bisa datang di thread mana saja; keadaan toko hanya diubah di thread utama. */
    private fun diUtama(isi: () -> Unit) { utama.post(isi) }

    override fun segarkan() {
        if (klien.isReady) { muatHarga(); muatMilik(null); return }
        if (menyambung) return
        menyambung = true
        klien.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(hasil: BillingResult) = diUtama {
                menyambung = false
                if (hasil.responseCode == BillingResponseCode.OK) { muatHarga(); muatMilik(null) }
                else { catat("sambung", hasil); status = StatusToko.TUTUP }
            }

            override fun onBillingServiceDisconnected() = diUtama { menyambung = false }
        })
    }

    private fun muatHarga() {
        val daftar = Produk.entries.map { QueryProductDetailsParams.Product.newBuilder().setProductId(it.id).setProductType(ProductType.INAPP).build() }
        klien.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(daftar).build()) { hasil, isi ->
            diUtama {
                if (hasil.responseCode != BillingResponseCode.OK) catat("harga", hasil)
                for (d in isi.productDetailsList) Produk.dari(d.productId)?.let { rincian[it] = d }
                harga = rincian.mapNotNull { (p, d) -> penawaran(d)?.let { p to it.formattedPrice } }.toMap()
                status = if (harga.isEmpty()) StatusToko.TUTUP else StatusToko.BUKA
            }
        }
    }

    private fun penawaran(d: ProductDetails): ProductDetails.OneTimePurchaseOfferDetails? =
        d.oneTimePurchaseOfferDetailsList?.firstOrNull() ?: d.oneTimePurchaseOfferDetails

    /** Daftar lengkap dari Google menggantikan catatan di HP, jadi pembelian yang dikembalikan uangnya ikut hilang. */
    private fun muatMilik(sesudah: ((Boolean) -> Unit)?) {
        klien.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(ProductType.INAPP).build()) { hasil, daftar ->
            diUtama {
                val beres = hasil.responseCode == BillingResponseCode.OK
                if (beres) {
                    val isi = pilah(daftar)
                    simpanMilik(isi.lunas)
                    tertunda = isi.tertunda
                    akui(isi.belumDiakui)
                } else catat("milik", hasil)
                sesudah?.invoke(beres)
            }
        }
    }

    override fun beli(activity: Activity, p: Produk) {
        val d = rincian[p]
        val tawaran = d?.let(::penawaran)
        if (d == null || tawaran == null) { kabar = Kabar.GAGAL; segarkan(); return }
        kabar = null
        val barang = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d)
        tawaran.offerToken?.let(barang::setOfferToken)
        val hasil = klien.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(barang.build())).build())
        if (hasil.responseCode != BillingResponseCode.OK) tolak(hasil)
    }

    override fun onPurchasesUpdated(hasil: BillingResult, daftar: List<Purchase>?) = diUtama {
        if (hasil.responseCode != BillingResponseCode.OK) { tolak(hasil); return@diUtama }
        val isi = pilah(daftar.orEmpty())
        val baru = isi.lunas - milik
        simpanMilik(milik + isi.lunas)
        tertunda = tertunda - isi.lunas + isi.tertunda
        akui(isi.belumDiakui)
        if (baru.isNotEmpty()) { kabar = Kabar.TERBELI; baru.forEach(onTerbeli) }
        else if (isi.tertunda.isNotEmpty()) kabar = Kabar.TERTUNDA
    }

    private fun tolak(hasil: BillingResult) {
        when (hasil.responseCode) {
            BillingResponseCode.USER_CANCELED -> Unit
            BillingResponseCode.ITEM_ALREADY_OWNED -> muatMilik { kabar = Kabar.PULIH }
            else -> { catat("beli", hasil); kabar = Kabar.GAGAL }
        }
    }

    /** Pembelian yang tidak diakui dalam tiga hari dibatalkan Google. Yang gagal dicoba lagi saat [segarkan]. */
    private fun akui(daftar: List<Purchase>) {
        for (p in daftar) {
            klien.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {
                if (it.responseCode != BillingResponseCode.OK) catat("akui", it)
            }
        }
    }

    override fun pulihkan() {
        if (!klien.isReady) { segarkan(); kabar = Kabar.GAGAL; return }
        muatMilik { beres -> kabar = if (!beres) Kabar.GAGAL else if (milik.isEmpty()) Kabar.PULIH_KOSONG else Kabar.PULIH }
    }

    private fun catat(apa: String, h: BillingResult) { Log.w("PixelMatrix", "toko: $apa ${h.responseCode} ${h.debugMessage}") }
}

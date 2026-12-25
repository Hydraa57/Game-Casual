import { useTranslations } from 'next-intl';
import { setRequestLocale } from 'next-intl/server';
import { SUPPORT_EMAIL } from '@pixelmatrix/shared';
import { DeleteAccountForm } from '@/components/DeleteAccountForm';
import { Link } from '@/i18n/navigation';

/**
 * Halaman hapus akun, alamatnya ditulis di Play Console.
 *
 * Google Play mewajibkan akun bisa dihapus dari luar aplikasi, untuk orang yang
 * aplikasinya sudah dicopot. Menyuruh mereka memasang lagi tidak dianggap cukup.
 */
export default async function DeleteAccountPage({
  params,
}: {
  params: Promise<{ locale: string }>;
}) {
  const { locale } = await params;
  setRequestLocale(locale);
  return <DeleteAccount />;
}

function DeleteAccount() {
  const t = useTranslations('deleteAccount');

  return (
    <main className="shell">
      <div className="topbar">
        <Link className="btn btn--small" href="/">
          ← {t('back')}
        </Link>
      </div>

      <h1 className="pageTitle">{t('title')}</h1>

      <section className="card">
        <p className="hint">{t('intro')}</p>
        <p className="hint">{t('purchases')}</p>
      </section>

      <section className="card">
        <h2 className="card__title">{t('appTitle')}</h2>
        <p className="hint">{t('app')}</p>
      </section>

      <section className="card">
        <h2 className="card__title">{t('formTitle')}</h2>
        <p className="hint">{t('form')}</p>
        <DeleteAccountForm />
      </section>

      <section className="card">
        <h2 className="card__title">{t('noPasswordTitle')}</h2>
        <p className="hint">{t('noPassword')}</p>
        <a className="btn btn--block" href={`mailto:${SUPPORT_EMAIL}`}>
          {SUPPORT_EMAIL}
        </a>
      </section>
    </main>
  );
}

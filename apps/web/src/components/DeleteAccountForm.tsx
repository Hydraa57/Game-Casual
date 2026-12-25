'use client';

import { useState } from 'react';
import { useTranslations } from 'next-intl';
import { ACCOUNT_API_URL } from '@pixelmatrix/shared';

type Step = 'form' | 'confirm' | 'busy' | 'done';
type Problem = 'invalidCredentials' | 'tooMany' | 'network';

const problemOf = (code: unknown): Problem =>
  code === 'tooMany' ? 'tooMany' : code === 'server' ? 'network' : 'invalidCredentials';

/** Hapus akun dengan nama dan sandinya, langsung ke layanan akun. */
export function DeleteAccountForm() {
  const t = useTranslations('deleteAccount');
  const [name, setName] = useState('');
  const [password, setPassword] = useState('');
  const [step, setStep] = useState<Step>('form');
  const [problem, setProblem] = useState<Problem | null>(null);

  async function erase(): Promise<void> {
    setStep('busy');
    setProblem(null);
    try {
      const response = await fetch(`${ACCOUNT_API_URL}/delete`, {
        method: 'POST',
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify({ name: name.trim(), password }),
      });
      const data = (await response.json()) as { ok: boolean; error?: string };
      if (data.ok) {
        setStep('done');
        return;
      }
      setProblem(problemOf(data.error));
    } catch {
      setProblem('network');
    }
    setStep('form');
  }

  if (step === 'done') {
    return (
      <p className="hint" role="status">
        {t('done')}
      </p>
    );
  }

  return (
    <form
      className="entry"
      onSubmit={(event) => {
        event.preventDefault();
        // Tidak ada jalan kembali setelah ini, jadi tombolnya ditekan dua kali.
        if (step === 'form') setStep('confirm');
        else if (step === 'confirm') void erase();
      }}
    >
      <label className="field">
        <span className="hud__label">{t('name')}</span>
        <input
          className="input"
          value={name}
          onChange={(event) => {
            setName(event.target.value);
            setStep('form');
          }}
          maxLength={12}
          autoComplete="username"
          autoCapitalize="none"
          autoCorrect="off"
          spellCheck={false}
          required
        />
      </label>
      <label className="field">
        <span className="hud__label">{t('password')}</span>
        <input
          className="input"
          type="password"
          value={password}
          onChange={(event) => {
            setPassword(event.target.value);
            setStep('form');
          }}
          autoComplete="current-password"
          required
        />
      </label>
      {problem !== null && (
        <p className="hint hint--warn" role="alert">
          {t(`errors.${problem}`)}
        </p>
      )}
      <button
        className={`btn btn--block${step === 'form' ? '' : ' btn--danger'}`}
        type="submit"
        disabled={step === 'busy'}
      >
        {t(step === 'busy' ? 'busy' : step === 'confirm' ? 'confirm' : 'submit')}
      </button>
    </form>
  );
}

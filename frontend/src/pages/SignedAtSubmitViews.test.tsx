import type { ReactNode } from 'react';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { afterEach, describe, expect, it } from 'vitest';
import { api } from '../api';
import { resetMockState } from '../api/mock';
import { MicroloanApplicationsPage } from './MicroloanApplicationsPage';
import { NotificationsPage } from './NotificationsPage';

const PROFILE = {
  lastName: 'Иванов',
  firstName: 'Иван',
  middleName: '',
  phone: '+375291234567',
  monthlyIncome: '2500',
  birthDate: '1990-05-10',
  sex: 'MALE' as const,
  country: 'BY',
  city: 'Минск',
};

async function seedSignedApplication() {
  resetMockState();
  await api.login('client@example.com', 'password123');
  await api.saveProfile(PROFILE);
  await api.requestPhoneVerification();
  await api.confirmPhoneVerification('1234');
  await api.uploadPassport(new File(['passport'], 'passport.png', { type: 'image/png' }));
  const app = await api.createMicroloanApplication({
    typeId: 'ml-type-1',
    amount: '500.00',
    termDays: 14,
    profile: PROFILE,
  });
  await api.login('admin@test.com', 'password123');
  await api.adminApproveMicroloanApplication(app.id);
  await api.login('client@example.com', 'password123');
  return app.id;
}

function renderPage(page: ReactNode) {
  render(<MemoryRouter>{page}</MemoryRouter>);
}

describe('signed-at-submit views', () => {
  afterEach(() => cleanup());

  it('issues the loan immediately after admin approval without a second signing step', async () => {
    await seedSignedApplication();

    renderPage(<MicroloanApplicationsPage />);

    expect(await screen.findByText('Заём выдан', {}, { timeout: 5000 })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Подписать' })).not.toBeInTheDocument();
    expect(screen.queryByPlaceholderText('Код из SMS')).not.toBeInTheDocument();
  }, 30000);

  it('requests the contract and exposes the ready PDF in notifications', async () => {
    await seedSignedApplication();

    renderPage(<MicroloanApplicationsPage />);

    fireEvent.click(await screen.findByRole('button', { name: 'Запросить договор (PDF)' }, { timeout: 5000 }));
    expect(await screen.findByText(/Готовим договор в PDF/)).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'Уведомления →' })).toHaveAttribute('href', '/notifications');
    expect(screen.queryByRole('button', { name: 'Подписать' })).not.toBeInTheDocument();

    await new Promise((resolve) => setTimeout(resolve, 2200));
    cleanup();
    renderPage(<NotificationsPage />);
    expect(await screen.findByText('Договор готов', {}, { timeout: 5000 })).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Скачать договор (PDF)' })).toBeInTheDocument();
  }, 30000);

  it('keeps the contract download available after the loan is repaid', async () => {
    const applicationId = await seedSignedApplication();
    await api.login('admin@test.com', 'password123');
    await api.adminMarkMicroloanRepaid(applicationId);
    await api.login('client@example.com', 'password123');

    renderPage(<MicroloanApplicationsPage />);

    expect(await screen.findByText('Погашен', {}, { timeout: 5000 })).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Запросить договор (PDF)' })).toBeInTheDocument();
  }, 30000);

  it('renders the LOAN_ISSUED notification without implying the PDF is ready', async () => {
    await seedSignedApplication();

    renderPage(<NotificationsPage />);

    expect(await screen.findByText('Заём выдан', {}, { timeout: 5000 })).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'К моим заявкам →' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Скачать договор (PDF)' })).not.toBeInTheDocument();
    expect(screen.queryByText(/Вашу заявку на микрозайм одобрили/)).not.toBeInTheDocument();
  }, 30000);
});

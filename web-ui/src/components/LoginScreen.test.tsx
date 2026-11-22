import { render, screen } from '@testing-library/react';
import { describe, it, expect } from 'vitest';
import { LoginScreen } from './LoginScreen';
import { AuthProvider } from '../context/AuthContext';

describe('LoginScreen Component', () => {
  it('renders login form with empty username and password fields', () => {
    render(
      <AuthProvider>
        <LoginScreen />
      </AuthProvider>
    );

    expect(screen.getByText('Smart Inventory Enterprise')).toBeInTheDocument();

    const usernameInput = screen.getByLabelText(/username/i) as HTMLInputElement;
    const passwordInput = screen.getByLabelText(/password/i) as HTMLInputElement;

    expect(usernameInput).toBeInTheDocument();
    expect(passwordInput).toBeInTheDocument();
    expect(usernameInput.value).toBe('');
    expect(passwordInput.value).toBe('');
  });
});

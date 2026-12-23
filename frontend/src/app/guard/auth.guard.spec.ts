import { firstValueFrom, of, throwError } from 'rxjs';
import { AuthGuard } from './auth.guard';
import { AuthService } from '../service/auth.service';

describe('AuthGuard', () => {
  const login = jasmine.createSpy('login');

  beforeEach(() => login.calls.reset());

  it('allows authenticated users', async () => {
    const guard = new AuthGuard({ loggedIn$: of(true), login } as unknown as AuthService);
    expect(await firstValueFrom(guard.canActivate())).toBeTrue();
    expect(login).not.toHaveBeenCalled();
  });

  it('redirects an unauthenticated user to login', async () => {
    const guard = new AuthGuard({ loggedIn$: of(false), login } as unknown as AuthService);
    expect(await firstValueFrom(guard.canActivate())).toBeFalse();
    expect(login).toHaveBeenCalledTimes(1);
  });

  it('redirects to login when authentication fails', async () => {
    const guard = new AuthGuard({
      loggedIn$: throwError(() => new Error('Authentication failed')), login
    } as unknown as AuthService);
    expect(await firstValueFrom(guard.canActivate())).toBeFalse();
    expect(login).toHaveBeenCalledTimes(1);
  });
});

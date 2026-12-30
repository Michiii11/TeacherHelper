import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot } from '@angular/router';
import { firstValueFrom, Observable, of, throwError } from 'rxjs';

import { adminGuard } from './admin.guard';
import { AuthService } from '../service/auth.service';
import { HttpService } from '../service/http.service';

describe('adminGuard', () => {
  let login: jasmine.Spy;
  let navigate: jasmine.Spy;
  let isAdmin: jasmine.Spy;

  const setup = (loggedIn: boolean, adminResult: Observable<boolean>) => {
    login = jasmine.createSpy('login');
    navigate = jasmine.createSpy('navigate');
    isAdmin = jasmine.createSpy('isAdmin').and.returnValue(adminResult);
    TestBed.configureTestingModule({
      providers: [
        { provide: Router, useValue: { navigate } },
        { provide: AuthService, useValue: { loggedIn$: of(loggedIn), login } },
        { provide: HttpService, useValue: { isAdmin } }
      ]
    });
  };

  const executeGuard = () => firstValueFrom(TestBed.runInInjectionContext(() =>
    adminGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)) as Observable<boolean>);

  it('should allow admins', async () => {
    setup(true, of(true));
    expect(await executeGuard()).toBeTrue();
    expect(isAdmin).toHaveBeenCalledTimes(1);
    expect(navigate).not.toHaveBeenCalled();
  });

  it('should block non-admins', async () => {
    setup(true, of(false));
    expect(await executeGuard()).toBeFalse();
    expect(navigate).toHaveBeenCalledWith(['/home']);
  });

  it('should ask guests to log in without checking admin privileges', async () => {
    setup(false, of(false));
    expect(await executeGuard()).toBeFalse();
    expect(login).toHaveBeenCalledTimes(1);
    expect(isAdmin).not.toHaveBeenCalled();
  });

  it('should block access when the admin check fails', async () => {
    setup(true, throwError(() => new Error('test network error')));
    expect(await executeGuard()).toBeFalse();
    expect(navigate).toHaveBeenCalledWith(['/home']);
  });
});

import { provideTranslateService } from '@ngx-translate/core';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { MatSnackBar } from '@angular/material/snack-bar';

import { NavigationComponent } from './navigation.component';
import { HttpService } from '../../service/http.service';
import { AuthService as Auth0Service } from '@auth0/auth0-angular';

class HttpServiceMock {
  isAdmin() {
    return of(true);
  }

  getUserInitials() {
    return 'A';
  }

  getUser() {
    return of({ username: 'admin' });
  }

  getMyNotifications() {
    return of([]);
  }

  markAsRead() {
    return of({});
  }

  deleteNotification() {
    return of({});
  }

  executeAction() {
    return of({});
  }

  respondToInvite() {
    return of({});
  }

  respondToJoinRequest() {
    return of({});
  }

  sendSystemInfoToSchool() {
    return of('ok');
  }

  sendSystemInfoToAll() {
    return of('ok');
  }

  getNotificationSocketUrl() {
    return '';
  }
}

class Auth0ServiceMock {
  isAuthenticated$ = of(true);
  logout = jasmine.createSpy('logout');
}

describe('NavigationComponent', () => {
  let component: NavigationComponent;
  let fixture: ComponentFixture<NavigationComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [NavigationComponent, NoopAnimationsModule],
      providers: [
        provideRouter([]),
        provideTranslateService({lang: 'de'}),
        { provide: HttpService, useClass: HttpServiceMock },
        { provide: Auth0Service, useClass: Auth0ServiceMock },
        { provide: MatSnackBar, useValue: { open: () => undefined } }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(NavigationComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});

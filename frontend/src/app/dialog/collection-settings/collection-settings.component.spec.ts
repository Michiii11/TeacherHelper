import { smokeTestProviders, testDialogProviders } from '../../testing/smoke-test-providers';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { CollectionSettingsComponent } from './collection-settings.component';

describe('CollectionSettingsComponent', () => {
  let component: CollectionSettingsComponent;
  let fixture: ComponentFixture<CollectionSettingsComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [CollectionSettingsComponent, NoopAnimationsModule],
      providers: [...smokeTestProviders(), ...testDialogProviders({ schoolId: 'qa-school', school: { id: 'qa-school', name: 'QA school', admin: { id: '1' }, members: [] }, currentUserId: 1 })]
    })
      .compileComponents();

    fixture = TestBed.createComponent(CollectionSettingsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});

import { smokeTestProviders, testDialogProviders } from '../../testing/smoke-test-providers';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { AddCollectionDialogComponent } from './add-collection-dialog.component';

describe('AddCollectionDialogComponent', () => {
  let component: AddCollectionDialogComponent;
  let fixture: ComponentFixture<AddCollectionDialogComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AddCollectionDialogComponent, NoopAnimationsModule],
      providers: [...smokeTestProviders(), ...testDialogProviders({})]
    })
    .compileComponents();

    fixture = TestBed.createComponent(AddCollectionDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});

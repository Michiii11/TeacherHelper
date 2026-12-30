import { smokeTestProviders, testDialogProviders } from '../../testing/smoke-test-providers';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { FolderNameDialogComponent } from './folder-name-dialog.component';

describe('FolderNameDialogComponent', () => {
  let component: FolderNameDialogComponent;
  let fixture: ComponentFixture<FolderNameDialogComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [FolderNameDialogComponent, NoopAnimationsModule],
      providers: [...smokeTestProviders(), ...testDialogProviders({ title: 'Folder', label: 'Name', confirmText: 'Save', cancelText: 'Cancel' })]
    })
    .compileComponents();

    fixture = TestBed.createComponent(FolderNameDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});

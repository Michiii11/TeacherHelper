import { FormControl } from '@angular/forms';
import { of } from 'rxjs';
import { smokeTestProviders } from '../../../testing/smoke-test-providers';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ExampleFocusSelectorComponent } from './example-focus-selector.component';

describe('ExampleFocusSelectorComponent', () => {
  let component: ExampleFocusSelectorComponent;
  let fixture: ComponentFixture<ExampleFocusSelectorComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ExampleFocusSelectorComponent, NoopAnimationsModule],
      providers: [...smokeTestProviders()]
    })
    .compileComponents();

    fixture = TestBed.createComponent(ExampleFocusSelectorComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('inputCtrl', new FormControl(''));
    fixture.componentRef.setInput('filteredFocusList', of([]));
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});

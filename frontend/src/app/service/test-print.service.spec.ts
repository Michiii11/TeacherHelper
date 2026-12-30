import { TestBed } from '@angular/core/testing';

import { PrintableTest, TestPrintOptions, TestPrintService } from './test-print.service';
import { Example, ExampleTypes } from '../model/Example';
import { TestExampleDTO } from '../model/Test';

describe('TestPrintService', () => {
  let service: TestPrintService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(TestPrintService);
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('uses the same measured pages for preview, copies, and solution sheets', async () => {
    const test = { name: 'Measured test', note: '', gradingSchema: [] } as unknown as PrintableTest;
    const entries: TestExampleDTO[] = [
      { example: { id: 'm1', type: ExampleTypes.OPEN, instruction: 'LONG',
          question: Array.from({length: 100}, (_, i) => `Marker ${i} formula $2x+3=7$`).join('\n'),
          solution: 'Solution marker', variables: [] } as unknown as Example,
        points: 2, title: 'Long task', variableValues: {} },
      { example: { id: 'm2', type: ExampleTypes.MULTIPLE_CHOICE, instruction: 'MC',
          question: 'Choose', options: [{text: 'One', correct: true}, {text: 'Two', correct: false}],
          variables: [] } as unknown as Example,
        points: 2, title: 'MC task', variableValues: {} },
    ];
    const options: TestPrintOptions = {
      printCopies: 1, includeSolutionSheet: true, getGradeRangeLabel: () => '-',
      getTaskSpacing: () => 48, getQuestionWithGapLabels: e => e.question,
      getLetter: n => String.fromCharCode(65+n),
      labels: {
        name: 'Name', class: 'Class', date: 'Date', achievedPoints: 'Points', gradeHeader: 'Grade',
        gradingKey: 'Grading', points: 'Points', exampleShort: 'Ex.', goodLuck: 'Good luck',
        untitled: 'Test', solutionSuffix: 'Solution', solutionNote: 'Answer sheet',
        noSolution: 'None', gap: 'Gap', imagePreviewAlt: 'Image', previewTitle: 'Preview',
        previewSubtitle: 'Preview', question: 'Question', pageBreak: 'Page break',
      },
    };
    const first = await service['measureSheets'](test, entries, options);
    const second = await service['measureSheets'](test, entries, {...options, printCopies: 2});
    const student = first.filter(html => !html.includes('solution-sheet'));
    const solution = first.filter(html => html.includes('solution-sheet'));
    expect(student.length).toBeGreaterThan(1);
    expect(solution.length).toBeGreaterThan(0);
    expect(second.length).toBe(student.length * 2 + solution.length);
    const preview = await service.buildPreviewHtml(test, entries, options);
    const doc = new DOMParser().parseFromString(preview, 'text/html');
    expect(doc.querySelectorAll('.print-sheet').length).toBe(first.length);
    expect(doc.querySelectorAll('.print-page-divider').length).toBe(first.length - 1);
    expect(doc.querySelectorAll('.solution-sheet').length).toBe(solution.length);
    const noSolutions = await service.buildPreviewHtml(test, entries, {...options, includeSolutionSheet: false});
    expect(noSolutions).not.toContain('class="print-sheet solution-sheet"');
  });
});

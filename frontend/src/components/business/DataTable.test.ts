import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import DataTable from './DataTable.vue';

const columns = [
  { key: 'name', label: 'Name', align: 'left' as const },
  { key: 'email', label: 'Email', align: 'left' as const },
  { key: 'status', label: 'Status', align: 'center' as const, width: '120px' },
];

const rows = [
  { name: 'Jane Doe', email: 'jane@example.test', status: 1 },
  { name: 'John Doe', email: 'john@example.test', status: 0 },
];

function mountTable(properties: {
  rows?: Array<Record<string, unknown>>;
  loading?: boolean;
  error?: string;
  empty?: string;
  density?: 'comfortable' | 'compact';
  caption?: string;
}) {
  return mount(DataTable, {
    props: {
      columns,
      rows: properties.rows ?? rows,
      loading: properties.loading ?? false,
      error: properties.error,
      empty: properties.empty ?? 'No users found',
      density: properties.density ?? 'comfortable',
      caption: properties.caption,
    },
    slots: {
      'cell-status': '<template #default="{ value }"><strong>{{ value }}</strong></template>',
    },
  });
}

describe('DataTable', () => {
  it('renders columns, scoped row cells, loading, empty, and error states', () => {
    const populated = mountTable({ caption: 'User directory' });
    const headers = populated.findAll('thead th');
    expect(headers.map((header) => header.text())).toEqual(['Name', 'Email', 'Status']);
    expect(headers[2]?.attributes('style')).toContain('width: 120px');
    expect(populated.find('tbody tr td').text()).toBe('Jane Doe');
    expect(populated.find('tbody strong').text()).toBe('1');
    expect(populated.find('caption').text()).toBe('User directory');

    const loading = mountTable({ loading: true });
    expect(loading.find('table').attributes('aria-busy')).toBe('true');
    expect(loading.find('[role="status"]').text()).toContain('Loading…');

    const empty = mountTable({ rows: [] });
    expect(empty.find('[role="status"]').text()).toContain('No users found');

    const failed = mountTable({ error: 'Unable to load users' });
    expect(failed.find('[role="alert"]').text()).toContain('Unable to load users');
  });

  it('supports comfortable and compact density', () => {
    const comfortable = mountTable({ density: 'comfortable' });
    const compact = mountTable({ density: 'compact' });

    expect(comfortable.find('tbody td').classes()).toContain('py-3');
    expect(compact.find('tbody td').classes()).toContain('py-2');
  });

  it('uses a sticky table header', () => {
    const wrapper = mountTable({});

    expect(wrapper.find('thead').classes()).toContain('sticky');
    expect(wrapper.find('thead').classes()).toContain('top-0');
  });
});

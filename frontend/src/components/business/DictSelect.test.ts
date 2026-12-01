import { flushPromises, mount } from '@vue/test-utils';
import { nextTick } from 'vue';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { loadDictOptions } from '@/api/system/dict';
import type { DictItemOptionResponse } from '@/api/system/types';
import DictSelect from './DictSelect.vue';

vi.mock('@/api/system/dict', () => ({
  loadDictOptions: vi.fn(),
}));

const options: DictItemOptionResponse[] = [
  { id: 'option-disabled', label: '已停用', value: 'DISABLED', sort: 2 },
  { id: 'option-active', label: '已启用', value: 'ACTIVE', sort: 1 },
];

describe('DictSelect', () => {
  beforeEach(() => {
    vi.mocked(loadDictOptions).mockReset();
  });

  it('loads options by dictionary code', async () => {
    vi.mocked(loadDictOptions).mockResolvedValue([]);

    mount(DictSelect, {
      props: { code: 'user-status', modelValue: null },
    });
    await flushPromises();

    expect(loadDictOptions).toHaveBeenCalledWith('user-status');
  });

  it('renders API options in their returned order', async () => {
    vi.mocked(loadDictOptions).mockResolvedValue(options);

    const wrapper = mount(DictSelect, {
      props: {
        code: 'user-status',
        modelValue: null,
        placeholder: '请选择状态',
      },
    });
    await flushPromises();

    const optionElements = wrapper.findAll('option');
    expect(optionElements.map((option) => option.text())).toEqual([
      '请选择状态',
      '已停用',
      '已启用',
    ]);
    expect(optionElements.map((option) => option.attributes('value'))).toEqual([
      '',
      'DISABLED',
      'ACTIVE',
    ]);
  });

  it('emits update:modelValue when an option is selected', async () => {
    vi.mocked(loadDictOptions).mockResolvedValue(options);

    const wrapper = mount(DictSelect, {
      props: { code: 'user-status', modelValue: null },
    });
    await flushPromises();

    await wrapper.find('select').setValue('ACTIVE');

    expect(wrapper.emitted('update:modelValue')).toEqual([['ACTIVE']]);
  });

  it('shows loading state while options are being fetched', async () => {
    let resolveOptions: (value: DictItemOptionResponse[]) => void = () => undefined;
    vi.mocked(loadDictOptions).mockImplementation(
      () =>
        new Promise<DictItemOptionResponse[]>((resolve) => {
          resolveOptions = resolve;
        }),
    );

    const wrapper = mount(DictSelect, {
      props: { code: 'user-status', modelValue: null },
    });
    await nextTick();

    const select = wrapper.find('select');
    expect(select.attributes('aria-busy')).toBe('true');
    expect(select.attributes('disabled')).toBeDefined();
    expect(wrapper.text()).toContain('正在加载');

    resolveOptions(options);
    await flushPromises();

    expect(select.attributes('aria-busy')).toBeUndefined();
    expect(select.attributes('disabled')).toBeUndefined();
    expect(wrapper.text()).toContain('已启用');
  });

  it('shows inline API errors', async () => {
    vi.mocked(loadDictOptions).mockRejectedValue(new Error('字典服务不可用'));

    const wrapper = mount(DictSelect, {
      props: { code: 'user-status', modelValue: null },
    });
    await flushPromises();

    const error = wrapper.find('[role="alert"]');
    expect(error.text()).toBe('字典服务不可用');
    expect(wrapper.find('select').attributes('aria-busy')).toBeUndefined();
  });

  it('respects the disabled prop', async () => {
    vi.mocked(loadDictOptions).mockResolvedValue(options);

    const wrapper = mount(DictSelect, {
      props: { code: 'user-status', modelValue: null, disabled: true },
    });
    await flushPromises();

    expect(wrapper.find('select').attributes('disabled')).toBeDefined();
  });
});
